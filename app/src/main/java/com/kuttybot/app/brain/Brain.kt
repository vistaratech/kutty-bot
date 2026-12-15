package com.kuttybot.app.brain

import com.kuttybot.app.i18n.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** What the robot should do with something you said. */
sealed class Action {
    data class Move(val speed: Float, val turn: Float, val ms: Long) : Action()
    data class Trick(val name: String) : Action()
    object Stop : Action()
    data class OpenApp(val app: AiApp) : Action()
    data class Mood(val mood: String) : Action()
    data class Timer(val minutes: Int) : Action()
    object Time : Action()
    object Joke : Action()
    data class Chat(val text: String) : Action()
}

object Moves {
    val FORWARD = Action.Move(0.6f, 0f, 1200)
    val BACK = Action.Move(-0.5f, 0f, 1000)
    val LEFT = Action.Move(0f, -0.8f, 700)
    val RIGHT = Action.Move(0f, 0.8f, 700)
}

enum class AiApp(val label: String, val pkg: String) {
    CLAUDE("Claude", "com.anthropic.claude"),
    GEMINI("Gemini", "com.google.android.apps.bard"),
    CHATGPT("ChatGPT", "com.openai.chatgpt")
}

enum class AiProvider { NONE, CLAUDE, GEMINI }

/** How big a model to use. Bigger knows more but answers slower. */
enum class AiTier { FAST, SMART, BEST }

/** Model choices per tier. Pure, unit tested. Checked with a real key on 2026-12-15. */
object AiModels {
    /** Tried in order; a busy or missing model falls through to the next (ending on the fast one). */
    val gemini: Map<AiTier, List<String>> = mapOf(
        AiTier.FAST to listOf("gemini-flash-lite-latest", "gemini-3.5-flash-lite"),
        AiTier.SMART to listOf("gemini-flash-latest", "gemini-3-flash-preview", "gemini-flash-lite-latest"),
        AiTier.BEST to listOf("gemini-pro-latest", "gemini-flash-latest", "gemini-3-flash-preview", "gemini-flash-lite-latest")
    )
    val claude: Map<AiTier, String> = mapOf(
        AiTier.FAST to "claude-haiku-5-5", AiTier.SMART to "claude-sonnet-5-5", AiTier.BEST to "claude-opus-5-5"
    )

    /** Gemini 3+ models take thinkingLevel; "low" halves the wait for a short spoken answer. Pro thinks fully. */
    fun quickThinking(model: String): Boolean =
        !model.contains("pro") && (model.endsWith("-latest") || model.startsWith("gemini-3") || model.startsWith("gemini-4"))
}

/** Turns spoken text into an [Action]. Checks the app language's words plus English. Pure Kotlin, unit tested. */
object CommandParser {
    private val accents = mapOf(
        'á' to 'a', 'à' to 'a', 'â' to 'a', 'ä' to 'a', 'é' to 'e', 'è' to 'e', 'ê' to 'e', 'ë' to 'e',
        'í' to 'i', 'ì' to 'i', 'î' to 'i', 'ï' to 'i', 'ó' to 'o', 'ò' to 'o', 'ô' to 'o', 'ö' to 'o',
        'ú' to 'u', 'ù' to 'u', 'û' to 'u', 'ü' to 'u', 'ñ' to 'n', 'ç' to 'c'
    )

    /** lower case, no accents, Devanagari digits -> 0-9, punctuation -> space, split into words. */
    fun words(raw: String): List<String> {
        val sb = StringBuilder()
        for (ch in raw.lowercase(Locale.ROOT)) {
            val c = accents[ch] ?: ch
            when {
                c in '०'..'९' -> sb.append('0' + (c - '०'))
                Character.isLetterOrDigit(c) || Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() } -> sb.append(c)
                else -> sb.append(' ')
            }
        }
        return sb.split(' ').filter { it.isNotEmpty() }
    }

    private fun matches(text: List<String>, keyword: String): Boolean {
        if (keyword.startsWith("=")) return text == words(keyword.drop(1))
        val k = words(keyword)
        if (k.isEmpty() || k.size > text.size) return false
        for (i in 0..text.size - k.size) {
            var ok = true
            for (j in k.indices) {
                val w = text[i + j]
                val last = j == k.size - 1
                if (if (last) !w.startsWith(k[j]) else w != k[j]) { ok = false; break }
            }
            if (ok) return true
        }
        return false
    }

    private fun has(text: List<String>, vararg lists: List<String>) = lists.any { l -> l.any { matches(text, it) } }

    fun parse(raw: String, lang: Lang = Lang.EN): Action {
        val t = words(raw)
        if (t.isEmpty()) return Action.Chat(raw)
        val p = LanguagePacks.of(lang)
        val e = LanguagePacks.EN
        // open an AI app
        if (has(t, p.open, e.open)) {
            when {
                has(t, LanguagePacks.claude) -> return Action.OpenApp(AiApp.CLAUDE)
                has(t, LanguagePacks.gemini) -> return Action.OpenApp(AiApp.GEMINI)
                has(t, LanguagePacks.chatgpt) -> return Action.OpenApp(AiApp.CHATGPT)
            }
        }
        // stop first (safety)
        if (has(t, p.stop, e.stop)) return Action.Stop
        // timer before moves: "10 minute timer" must not be read as anything else
        if (has(t, p.timer, e.timer)) {
            val n = t.firstNotNullOfOrNull { it.toIntOrNull() } ?: 25
            return Action.Timer(n.coerceIn(1, 180))
        }
        if (has(t, p.forward, e.forward)) return Moves.FORWARD
        if (has(t, p.back, e.back)) return Moves.BACK
        if (has(t, p.left, e.left)) return Moves.LEFT
        if (has(t, p.right, e.right)) return Moves.RIGHT
        if (has(t, p.spin, e.spin)) return Action.Trick("spin")
        if (has(t, p.dance, e.dance)) return Action.Trick("dance")
        if (has(t, p.nod, e.nod)) return Action.Trick("nod")
        if (has(t, p.wiggle, e.wiggle)) return Action.Trick("wiggle")
        if (has(t, p.sleep, e.sleep)) return Action.Mood("sleepy")
        if (has(t, p.love, e.love)) return Action.Mood("love")
        if (has(t, p.angry, e.angry)) return Action.Mood("angry")
        if (has(t, p.time, e.time)) return Action.Time
        if (has(t, p.joke, e.joke)) return Action.Joke
        return Action.Chat(raw)
    }
}

/** The AI may end a reply with one tag like [trick:dance]; the app does it and does not say it. */
object AiTags {
    private val tag = Regex("\\[\\s*(move|trick|mood|timer)\\s*:\\s*([a-zA-Z0-9]+)\\s*]", RegexOption.IGNORE_CASE)
    private val leftover = Regex("\\[[^\\]]{0,30}]")

    fun extract(reply: String): Pair<String, List<Action>> {
        val actions = tag.findAll(reply).mapNotNull { m ->
            val v = m.groupValues[2].lowercase(Locale.ROOT)
            when (m.groupValues[1].lowercase(Locale.ROOT)) {
                "move" -> when (v) { "forward" -> Moves.FORWARD; "back" -> Moves.BACK; "left" -> Moves.LEFT; "right" -> Moves.RIGHT; else -> null }
                "trick" -> v.takeIf { it in setOf("spin", "dance", "nod", "wiggle", "happy") }?.let { Action.Trick(it) }
                "mood" -> v.takeIf { it in setOf("happy", "love", "sleepy", "angry", "normal") }?.let { Action.Mood(it) }
                "timer" -> v.toIntOrNull()?.let { Action.Timer(it.coerceIn(1, 180)) }
                else -> null
            }
        }.toList().take(2)
        val clean = reply.replace(tag, "").replace(leftover, "").replace(Regex("\\s+"), " ").trim()
        return clean to actions
    }
}

/** Why an AI answer failed, so the robot can say something useful instead of "internet problem". */
enum class AiError { NETWORK, KEY, MODEL, BUSY }

data class AiReply(val text: String, val actions: List<Action>, val error: AiError? = null) {
    val failed: Boolean get() = error != null
}

class ApiError(val code: Int, val body: String) : RuntimeException("HTTP $code ${body.take(120)}")

/** Maps an HTTP failure to what the user can do about it. Pure, unit tested. */
fun aiErrorOf(e: Exception): AiError = when {
    e is java.net.SocketTimeoutException -> AiError.BUSY   // the model was too slow
    e !is ApiError -> AiError.NETWORK
    e.code == 401 || e.code == 403 -> AiError.KEY
    e.code == 400 && e.body.contains("API key", ignoreCase = true) -> AiError.KEY
    e.code == 400 || e.code == 404 -> AiError.MODEL
    e.code == 429 || e.code >= 500 -> AiError.BUSY
    else -> AiError.NETWORK
}

/** Optional cloud brain: the robot answers in its own voice. Needs your own API key (Settings). */
class AiClient {
    var provider: AiProvider = AiProvider.NONE
    var apiKey: String = ""
    var model: String = ""
    var robotName: String = "Kutty"
    var ownerName: String = ""
    var lang: Lang = Lang.EN
    var kidsMode: Boolean = true
    var tier: AiTier = AiTier.FAST

    private val history = ArrayList<Pair<String, String>>()   // role, text

    val enabled: Boolean get() = provider != AiProvider.NONE && apiKey.isNotBlank()

    fun clearHistory() = synchronized(history) { history.clear() }

    private fun system(): String = buildString {
        append("You are $robotName, a small, cheerful two-wheeled desk robot whose face is a phone screen. ")
        if (ownerName.isNotBlank()) append("Your owner's name is $ownerName. ")
        append("The app language is ${lang.englishName}. Reply in the language and script the user used; ")
        append("if they mix languages (for example Tanglish, which is Tamil written in English letters, or Hinglish), reply in the same mix. ")
        append("Answer in one or two short spoken sentences, no lists, no markdown, no emoji. ")
        append("You can act: when the user asks you to move or show a trick, end your reply with exactly one tag from ")
        append("[move:forward] [move:back] [move:left] [move:right] [trick:spin] [trick:dance] [trick:nod] [trick:wiggle] ")
        append("[mood:happy] [mood:love] [mood:sleepy] [mood:angry] [timer:MINUTES]. Never add a tag unless they asked for that action. ")
        if (kidsMode) {
            append("The person talking to you may be a child. Keep every answer kind, safe and suitable for young children. ")
            append("Never ask for personal details such as full name, address, school, photos or phone number. ")
            append("If asked about something unsafe, scary or meant for adults, gently say it is a question for a trusted grown-up and change the subject. ")
        }
        append("If someone asks, say honestly that you are an AI robot.")
    }

    /** [remember] = false for a one-off question (the Settings key test) that is not part of the chat. */
    suspend fun ask(text: String, remember: Boolean = true): AiReply = withContext(Dispatchers.IO) {
        val snapshot = if (!remember) listOf("user" to text) else synchronized(history) {
            history.add("user" to text)
            // keep it short and always start with the user (the APIs require that)
            while (history.size > 12 || history.firstOrNull()?.first == "assistant") history.removeAt(0)
            history.toList()
        }
        var error: AiError? = null
        val raw = try {
            when (provider) {
                AiProvider.CLAUDE -> claude(snapshot)
                AiProvider.GEMINI -> gemini(snapshot)
                AiProvider.NONE -> ""
            }
        } catch (e: Exception) {
            error = aiErrorOf(e)
            null
        }
        if (remember) synchronized(history) {
            if (raw.isNullOrBlank()) { if (history.lastOrNull()?.first == "user") history.removeAt(history.size - 1) }
            else history.add("assistant" to raw)
        }
        if (raw == null) return@withContext AiReply("", emptyList(), error ?: AiError.NETWORK)
        val (clean, actions) = AiTags.extract(raw)
        AiReply(clean, actions)
    }

    private fun post(url: String, headers: Map<String, String>, body: JSONObject, readTimeoutMs: Int = 30000): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = readTimeoutMs
        c.doOutput = true
        c.setRequestProperty("content-type", "application/json")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw ApiError(code, text)
        return JSONObject(text)
    }

    private fun claude(h: List<Pair<String, String>>): String {
        val msgs = JSONArray()
        h.forEach { (role, t) -> msgs.put(JSONObject().put("role", role).put("content", t)) }
        val body = JSONObject()
            .put("model", model.ifBlank { AiModels.claude.getValue(tier) })
            .put("max_tokens", 220)
            .put("system", system())
            .put("messages", msgs)
        val res = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01"),
            body
        )
        val content = res.optJSONArray("content") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val part = content.getJSONObject(i)
            if (part.optString("type") == "text") sb.append(part.optString("text"))
        }
        return sb.toString().trim()
    }

    private fun gemini(h: List<Pair<String, String>>): String {
        val contents = JSONArray()
        h.forEach { (role, t) ->
            contents.put(JSONObject().put("role", if (role == "user") "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", t))))
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system()))))
            .put("contents", contents)
        // Google retires pinned model names (gemini-2.5-flash is gone for new keys), so use "latest" aliases
        // and fall back down the list when a model is busy, missing, out of quota or too slow.
        val candidates = if (model.isBlank()) AiModels.gemini.getValue(tier) else listOf(model.trim())
        var res: JSONObject? = null
        var last: Exception? = null
        for ((i, m) in candidates.withIndex()) {
            val final = i == candidates.size - 1
            val b = JSONObject(body.toString())
            if (AiModels.quickThinking(m)) {
                b.put("generationConfig", JSONObject().put("thinkingConfig", JSONObject().put("thinkingLevel", "low")))
            }
            try {
                res = post(
                    "https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent",
                    mapOf("x-goog-api-key" to apiKey), b,
                    readTimeoutMs = if (final) 30000 else 12000   // a slow big model should not keep the robot silent
                )
                break
            } catch (e: ApiError) {
                last = e
                if (aiErrorOf(e) == AiError.KEY) throw e   // a wrong key is wrong for every model
            } catch (e: java.net.SocketTimeoutException) {
                last = e
            }
        }
        if (res == null) throw last ?: ApiError(0, "")
        val parts = res.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (!part.optBoolean("thought")) sb.append(part.optString("text"))
        }
        return sb.toString().trim()
    }
}
