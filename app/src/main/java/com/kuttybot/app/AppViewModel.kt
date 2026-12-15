package com.kuttybot.app

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.kuttybot.app.agent.DueBus
import com.kuttybot.app.agent.Reminder
import com.kuttybot.app.brain.Action
import com.kuttybot.app.brain.AiApp
import com.kuttybot.app.brain.AiClient
import com.kuttybot.app.brain.AiError
import com.kuttybot.app.brain.AiProvider
import com.kuttybot.app.brain.CommandParser
import com.kuttybot.app.brain.Moves
import com.kuttybot.app.i18n.Lang
import com.kuttybot.app.program.Block
import com.kuttybot.app.program.ProgramCodec
import com.kuttybot.app.program.Step
import com.kuttybot.app.robot.FoundRobot
import com.kuttybot.app.robot.OtaResult
import com.kuttybot.app.robot.Telemetry
import com.kuttybot.app.ui.Perms
import com.kuttybot.app.util.CrashLog
import com.kuttybot.app.voice.BeatDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

enum class Screen { FACE, HOME, DRIVE, TALK, GAMES, AGENT, CODE, SETTINGS, ONBOARD }
enum class Mood { NORMAL, HAPPY, LOVE, SLEEPY, ANGRY, SEARCH }

/** [ai] = written by the AI model (shown with an "AI" tag, so people always know). */
data class ChatMsg(val fromMe: Boolean, val text: String, val offerApps: Boolean = false, val ai: Boolean = false)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as KuttyApp
    private val ctx: Context get() = app
    private val settings = app.settings

    val robot = app.robot
    val voice = app.voice
    val tracker = app.tracker
    private val reminderStore = app.reminders
    val ai = AiClient()
    private val beat = BeatDetector()

    var screen by mutableStateOf(if (settings.onboarded) Screen.HOME else Screen.ONBOARD)
    var mood by mutableStateOf(Mood.HAPPY)
    var lang by mutableStateOf(settings.lang)
        private set
    val chat = mutableStateListOf<ChatMsg>()
    var reminders by mutableStateOf(reminderStore.load())
        private set
    var canExactAlarms by mutableStateOf(reminderStore.canExact())
        private set

    // settings (edited on the Settings screen, written by saveSettings)
    var robotName by mutableStateOf(settings.robotName)
    var ownerName by mutableStateOf(settings.ownerName)
    var eyeColor by mutableStateOf(settings.eyeColor)
    var faceArea by mutableStateOf(settings.faceArea)
    var provider by mutableStateOf(settings.provider)
    var apiKey by mutableStateOf(settings.apiKey)
    var model by mutableStateOf(settings.model)
    var greet by mutableStateOf(settings.greet)
    var flipFollow by mutableStateOf(settings.flipFollow)
    var aiOff by mutableStateOf(settings.aiOff)
        private set
    var aiTier by mutableStateOf(settings.aiTier)
    var voiceRate by mutableFloatStateOf(settings.voiceRate)
    var kidsMode by mutableStateOf(settings.kidsMode)
    var advanced by mutableStateOf(settings.advanced)

    // games / agent
    var following by mutableStateOf(false)
    var peekaboo by mutableStateOf(false)
    var partyOn by mutableStateOf(false)
    var timerLeft by mutableIntStateOf(0)       // seconds, 0 = off
    var timerTotal by mutableIntStateOf(25 * 60)
    var speedScale by mutableStateOf(0.8f)
    var thinking by mutableStateOf(false)
    var otaStatus by mutableStateOf<String?>(null)
    var showPicker by mutableStateOf(false)
    var aiTesting by mutableStateOf(false)
        private set
    var aiTestResult by mutableStateOf<String?>(null)
        private set

    // block coding
    val program = mutableStateListOf<Step>().apply { addAll(ProgramCodec.decode(settings.program)) }
    var programRepeat by mutableStateOf(false)
    var runningStep by mutableIntStateOf(-1)

    private var timerJob: Job? = null
    private var followJob: Job? = null
    private var moveJob: Job? = null
    private var partyJob: Job? = null
    private var programJob: Job? = null
    private var lastFaceSeen = 0L
    private var lastGreet = 0L
    private var lastInteraction = System.currentTimeMillis()
    private var lastFallLine = 0L
    private var beatsSeen = 0

    private var lctx: Context? = null
    private var lctxLang: Lang? = null
    /** Context in the app language, for lines the robot says. */
    private fun l(): Context {
        if (lctxLang != lang || lctx == null) { lctx = app.localized(); lctxLang = lang }
        return lctx!!
    }
    private fun str(@StringRes id: Int, vararg args: Any): String = l().getString(id, *args)

    init {
        applyAi()
        tracker.flipX = flipFollow
        viewModelScope.launch { DueBus.due.collect { text -> say(str(R.string.reply_reminder, text)); robot.trick("happy"); mood = Mood.HAPPY } }
        // greet when someone sits at the desk (face appears after a long gap) while the face screen is on
        viewModelScope.launch {
            tracker.face.collect { f ->
                if (f == null) return@collect
                val now = System.currentTimeMillis()
                if (greet && screen == Screen.FACE && !following && now - lastFaceSeen > 120_000 && now - lastGreet > 300_000) {
                    lastGreet = now
                    touch()
                    say(str(R.string.reply_greet))
                    robot.trick("nod")
                }
                if (peekaboo && now - lastFaceSeen > 1500) {   // face came back
                    mood = Mood.HAPPY; say(str(R.string.reply_peekaboo)); robot.trick("happy")
                }
                lastFaceSeen = now
            }
        }
        // peekaboo search look + falls asleep when nobody plays for 5 minutes
        viewModelScope.launch {
            while (isActive) {
                delay(500)
                val now = System.currentTimeMillis()
                if (peekaboo && now - lastFaceSeen > 1500) mood = Mood.SEARCH
                val busy = following || peekaboo || partyOn || runningStep >= 0 || timerLeft > 0
                if (screen == Screen.FACE && !busy && mood != Mood.SLEEPY && now - lastInteraction > 5 * 60_000) mood = Mood.SLEEPY
            }
        }
        // the robot reacts to what happens to its body
        viewModelScope.launch {
            var prev = -1
            robot.telem.collect { t ->
                if (prev != -1 && t.state != prev) {
                    val now = System.currentTimeMillis()
                    when (t.state) {
                        Telemetry.FALLEN -> if (prev == Telemetry.BALANCE && now - lastFallLine > 20_000) {
                            lastFallLine = now; mood = Mood.SEARCH; say(str(R.string.reply_fell))
                        }
                        Telemetry.BALANCE -> if (prev == Telemetry.STANDUP) mood = Mood.HAPPY
                        Telemetry.LOW_BAT -> { mood = Mood.SLEEPY; say(str(R.string.reply_low_battery)) }
                    }
                }
                prev = t.state
            }
        }
        // reconnect to the robot we know, if setup is done and Bluetooth is allowed
        if (settings.onboarded && robot.hasSavedRobot && Perms.granted(ctx, Perms.ble)) robot.connect()
    }

    // ---------------- settings ----------------
    /** Gemini key built into this APK (from local.properties), so the robot can chat without setup. */
    private val builtInKey: String get() = BuildConfig.DEFAULT_GEMINI_KEY   // getter: safe to use from init {}

    /** No own key, AI not switched off, and not Claude (Claude needs your own key). */
    val usingBuiltInKey: Boolean
        get() = apiKey.isBlank() && builtInKey.isNotEmpty() && !aiOff && provider != AiProvider.CLAUDE

    /** What the AI chips show: Gemini when the built-in key is doing the talking. */
    val shownProvider: AiProvider get() = if (usingBuiltInKey) AiProvider.GEMINI else provider

    fun pickProvider(p: AiProvider) {
        provider = p
        aiOff = p == AiProvider.NONE
        settings.aiOff = aiOff
        saveSettings()
    }

    fun applyAi() {
        val builtIn = usingBuiltInKey
        ai.provider = if (builtIn) AiProvider.GEMINI else provider
        ai.apiKey = if (builtIn) builtInKey else apiKey
        ai.model = model; ai.robotName = robotName; ai.tier = aiTier
        ai.ownerName = ownerName; ai.lang = lang; ai.kidsMode = kidsMode
    }

    fun saveSettings() {
        settings.robotName = robotName.trim().ifBlank { "Kutty" }
        settings.ownerName = ownerName.trim()
        settings.eyeColor = eyeColor; settings.faceArea = faceArea
        settings.provider = provider; settings.model = model.trim()
        if (apiKey != settings.apiKey) settings.apiKey = apiKey
        settings.greet = greet; settings.flipFollow = flipFollow; settings.kidsMode = kidsMode; settings.advanced = advanced
        settings.aiTier = aiTier; settings.voiceRate = voiceRate
        voice.rate = voiceRate
        tracker.flipX = flipFollow
        applyAi()
    }

    /** The Activity restarts itself to load the new language's text. */
    fun setLanguage(l: Lang) {
        if (l == lang) return
        lang = l; settings.lang = l; voice.lang = l
        applyAi()
    }

    fun finishOnboarding() {
        saveSettings()
        settings.onboarded = true
        screen = Screen.HOME
    }

    fun refreshAlarmPermission() {
        val now = reminderStore.canExact()
        if (now && !canExactAlarms) reminderStore.rescheduleAll()
        canExactAlarms = now
    }

    // ---------------- talking ----------------
    fun say(text: String) = voice.say(text)

    /** Someone did something: wake up if sleeping. */
    fun touch() {
        lastInteraction = System.currentTimeMillis()
        if (mood == Mood.SLEEPY) mood = Mood.HAPPY
    }

    fun listen() {
        if (voice.listening.value) { voice.stopListening(); return }
        if (!voice.canListen) { reply(str(R.string.reply_no_speech)); return }
        if (partyOn) stopParty()
        touch()
        voice.listen { heard -> onUtterance(heard) }
    }

    fun onUtterance(text: String) {
        if (text.isBlank()) return
        touch()
        addChat(ChatMsg(true, text.trim()))
        handle(CommandParser.parse(text, lang))
    }

    private fun addChat(m: ChatMsg) {
        chat.add(m)
        while (chat.size > 60) chat.removeAt(0)
    }

    private fun handle(a: Action) {
        when (a) {
            is Action.Move -> { reply(str(R.string.reply_on_my_way)); move(a.speed, a.turn, a.ms) }
            is Action.Trick -> { reply(trickLine(a.name)); robot.trick(a.name); mood = Mood.HAPPY }
            Action.Stop -> { stopAll(); reply(str(R.string.reply_stopping)) }
            is Action.OpenApp -> { reply(str(R.string.reply_opening_app, a.app.label)); openApp(a.app) }
            is Action.Mood -> { mood = moodOf(a.mood); reply(moodLine(mood)) }
            is Action.Timer -> { startTimer(a.minutes); reply(str(R.string.reply_timer_started, a.minutes)) }
            Action.Time -> reply(str(R.string.reply_time, DateFormat.getTimeFormat(ctx).format(Date())))
            Action.Joke -> { reply(l().resources.getStringArray(R.array.jokes).random()); mood = Mood.HAPPY; robot.trick("wiggle") }
            is Action.Chat -> chatWithAi(a.text)
        }
    }

    private fun moodOf(s: String) = runCatching { Mood.valueOf(s.uppercase()) }.getOrDefault(Mood.HAPPY)

    /** Actions the AI asked for with a tag: done quietly, its own words were already said. */
    private fun runAiAction(a: Action) {
        when (a) {
            is Action.Move -> move(a.speed, a.turn, a.ms)
            is Action.Trick -> { robot.trick(a.name); mood = Mood.HAPPY }
            is Action.Mood -> mood = moodOf(a.mood)
            is Action.Timer -> startTimer(a.minutes)
            else -> Unit
        }
    }

    private fun chatWithAi(text: String) {
        if (!ai.enabled) {
            val q = str(R.string.reply_offer_ai_apps)
            addChat(ChatMsg(false, q, offerApps = true))
            say(q)
            return
        }
        thinking = true
        viewModelScope.launch {
            val r = ai.ask(text)
            thinking = false
            r.error?.let { e -> reply(aiErrorText(e)); return@launch }
            val words = r.text.ifBlank { if (r.actions.isEmpty()) str(R.string.reply_dont_know) else "" }
            if (words.isNotBlank()) { addChat(ChatMsg(false, words, ai = true)); say(words) }
            r.actions.forEach { runAiAction(it) }
        }
    }

    private fun reply(text: String) { addChat(ChatMsg(false, text)); say(text) }

    private fun aiErrorText(e: AiError) = str(when (e) {
        AiError.KEY -> R.string.reply_ai_key_error
        AiError.MODEL -> R.string.reply_ai_model_error
        AiError.BUSY -> R.string.reply_ai_busy
        AiError.NETWORK -> R.string.reply_ai_error
    })

    /** Settings > AI brain > Save & test: saves the key and asks the AI one short question. */
    fun testAi() {
        saveSettings()
        if (!ai.enabled) { aiTestResult = str(R.string.ai_test_no_key); return }
        aiTesting = true
        aiTestResult = str(R.string.ai_test_running)
        viewModelScope.launch {
            val r = ai.ask("Say hello to me in one short, friendly sentence.", remember = false)
            aiTesting = false
            aiTestResult = r.error?.let { aiErrorText(it) } ?: str(R.string.ai_test_ok, robotName, r.text)
            if (r.error == null) say(r.text)   // so the voice speed can be heard too
        }
    }

    private fun trickLine(n: String) = when (n) {
        "dance" -> str(R.string.trick_dance); "spin" -> str(R.string.trick_spin); "nod" -> str(R.string.trick_nod); else -> str(R.string.trick_other)
    }
    private fun moodLine(m: Mood) = when (m) {
        Mood.SLEEPY -> str(R.string.mood_sleepy_line); Mood.LOVE -> str(R.string.mood_love_line); Mood.ANGRY -> str(R.string.mood_angry_line); else -> str(R.string.mood_happy_line)
    }

    fun openApp(a: AiApp) {
        val pm = ctx.packageManager
        val launch = pm.getLaunchIntentForPackage(a.pkg)
        val intent = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${a.pkg}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(intent) } catch (e: ActivityNotFoundException) { }
    }

    // ---------------- moving ----------------
    fun move(speed: Float, turn: Float, ms: Long) {
        moveJob?.cancel()
        moveJob = viewModelScope.launch {
            val end = System.currentTimeMillis() + ms
            while (isActive && System.currentTimeMillis() < end) { robot.drive(speed, turn); delay(100) }
            robot.drive(0f, 0f)
        }
    }

    /** STOP means stop everything that moves. */
    fun stopAll() {
        moveJob?.cancel()
        stopProgram(); stopParty()
        if (following) { following = false; followJob?.cancel() }
        robot.drive(0f, 0f); robot.send("K,none")
    }

    // ---------------- desk agent ----------------
    fun startTimer(minutes: Int) {
        timerJob?.cancel()
        timerTotal = minutes * 60
        timerLeft = minutes * 60
        timerJob = viewModelScope.launch {
            while (isActive && timerLeft > 0) { delay(1000); timerLeft -= 1 }
            if (timerLeft == 0) {
                mood = Mood.HAPPY
                say(str(R.string.reply_timer_done))
                robot.trick("dance")
            }
        }
    }
    fun stopTimer() { timerJob?.cancel(); timerLeft = 0 }

    fun addReminder(h: Int, m: Int, text: String) { reminders = reminderStore.add(h, m, text) }
    fun toggleReminder(id: Int) { reminders = reminderStore.toggle(id) }
    fun removeReminder(r: Reminder) { reminders = reminderStore.remove(r.id) }

    // ---------------- games ----------------
    fun startCamera(owner: LifecycleOwner) = tracker.start(owner)

    /** Camera off when nothing needs it (battery + privacy). */
    private fun releaseCameraIfIdle() { if (!following && !peekaboo && !greet) tracker.stop() }

    fun setGreeting(on: Boolean, owner: LifecycleOwner) {
        greet = on; saveSettings()
        if (on) tracker.start(owner) else releaseCameraIfIdle()
    }

    fun toggleFollow(owner: LifecycleOwner) {
        following = !following
        followJob?.cancel()
        if (!following) { robot.drive(0f, 0f); releaseCameraIfIdle(); return }
        touch()
        tracker.start(owner)
        mood = Mood.NORMAL
        followJob = viewModelScope.launch {
            while (isActive && following) {
                val f = tracker.face.value
                if (f != null && System.currentTimeMillis() - f.at < 600) {
                    val turn = (f.x * 0.9f).coerceIn(-0.7f, 0.7f)
                    val speed = when { f.size < 0.18f -> 0.35f; f.size > 0.38f -> -0.3f; else -> 0f }
                    robot.drive(speed, turn)
                    mood = Mood.HAPPY
                } else {
                    robot.drive(0f, 0f); mood = Mood.SEARCH
                }
                delay(100)
            }
        }
    }

    fun togglePeekaboo(owner: LifecycleOwner) {
        peekaboo = !peekaboo
        if (peekaboo) { touch(); tracker.start(owner); say(str(R.string.reply_peekaboo_start)) } else { mood = Mood.HAPPY; releaseCameraIfIdle() }
    }

    /** With the mic: moves to the beat of music playing nearby for 30 s. Without: a fixed routine. */
    fun danceParty(withMic: Boolean) {
        if (partyOn) { stopParty(); return }
        voice.stopListening()
        partyOn = true
        beatsSeen = 0
        touch()
        partyJob = viewModelScope.launch {
            say(str(R.string.reply_dance_party))
            val moods = listOf(Mood.HAPPY, Mood.LOVE, Mood.HAPPY, Mood.NORMAL)
            var heard = false
            if (withMic) {
                delay(1500)   // let the voice finish, so it is not taken for a beat
                var side = 1f
                heard = beat.start(this) {
                    beatsSeen++
                    side = -side
                    robot.drive(0f, 0.7f * side)
                    mood = if (beatsSeen % 4 == 0) Mood.LOVE else Mood.HAPPY
                }
                if (heard) {
                    val start = System.currentTimeMillis()
                    var fallbackDone = false
                    while (isActive && System.currentTimeMillis() - start < 30_000) {
                        if (!fallbackDone && beatsSeen == 0 && System.currentTimeMillis() - start > 6000) { fallbackDone = true; robot.trick("dance") }
                        delay(250)
                    }
                }
            }
            if (!heard) repeat(2) {
                robot.trick("dance")
                for (m in moods) { mood = m; delay(900) }
            }
            stopParty()
        }
    }

    fun stopParty() {
        beat.stop()
        partyJob?.cancel(); partyJob = null
        if (partyOn) { partyOn = false; robot.drive(0f, 0f); mood = Mood.HAPPY }
    }

    // ---------------- block coding ----------------
    fun addBlock(b: Block) {
        if (program.size >= ProgramCodec.MAX_STEPS) return
        program.add(Step(b, if (b == Block.SAY) str(R.string.code_say_default) else ""))
        saveProgram()
    }
    fun removeBlock(i: Int) { if (i in program.indices) { program.removeAt(i); saveProgram() } }
    fun moveBlock(i: Int, by: Int) {
        val j = i + by
        if (i !in program.indices || j !in program.indices) return
        val s = program[i]; program[i] = program[j]; program[j] = s
        saveProgram()
    }
    fun setSayText(i: Int, text: String) { if (i in program.indices) { program[i] = program[i].copy(text = text.take(120)); saveProgram() } }
    fun clearProgram() { stopProgram(); program.clear(); saveProgram() }
    private fun saveProgram() { settings.program = ProgramCodec.encode(program) }

    fun runProgram() {
        if (runningStep >= 0) { stopProgram(); return }
        if (program.isEmpty()) return
        touch()
        programJob = viewModelScope.launch {
            val steps = program.toList()
            repeat(if (programRepeat) 2 else 1) {
                steps.forEachIndexed { i, s -> runningStep = i; runBlock(s) }
            }
            runningStep = -1
            robot.drive(0f, 0f)
            mood = Mood.HAPPY
        }
    }

    fun stopProgram() {
        programJob?.cancel(); programJob = null
        if (runningStep >= 0) { runningStep = -1; robot.drive(0f, 0f); robot.send("K,none") }
    }

    private suspend fun driveFor(m: Action.Move) {
        val end = System.currentTimeMillis() + m.ms
        while (System.currentTimeMillis() < end) { robot.drive(m.speed, m.turn); delay(100) }
        robot.drive(0f, 0f)
        delay(300)
    }

    private suspend fun runBlock(s: Step) {
        when (s.block) {
            Block.FORWARD -> driveFor(Moves.FORWARD)
            Block.BACK -> driveFor(Moves.BACK)
            Block.LEFT -> driveFor(Moves.LEFT)
            Block.RIGHT -> driveFor(Moves.RIGHT)
            Block.SPIN -> { robot.trick("spin"); delay(1900) }
            Block.DANCE -> { mood = Mood.HAPPY; robot.trick("dance"); delay(3900) }
            Block.NOD -> { robot.trick("nod"); delay(1800) }
            Block.WIGGLE -> { robot.trick("wiggle"); delay(2000) }
            Block.HAPPY -> { mood = Mood.HAPPY; delay(1200) }
            Block.LOVE -> { mood = Mood.LOVE; delay(1200) }
            Block.SLEEPY -> { mood = Mood.SLEEPY; delay(1200) }
            Block.WAIT -> delay(1000)
            Block.SAY -> { say(s.text); delay(600L + 65L * s.text.length.coerceAtMost(120)) }
        }
    }

    // ---------------- robot picker / owner code ----------------
    fun pickRobot(r: FoundRobot) = robot.connect(r.address)

    // ---------------- firmware update ----------------
    val bundledFirmwareVersion: String? by lazy {
        runCatching { ctx.assets.open("firmware/version.txt").bufferedReader().use { it.readText().trim() } }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun updateFromBundle() {
        viewModelScope.launch {
            val bin = withContext(Dispatchers.IO) { runCatching { ctx.assets.open("firmware/kuttybot.bin").use { it.readBytes() } }.getOrNull() }
            if (bin == null) { otaStatus = str(R.string.ota_bad_file); return@launch }
            sendFirmware(bin)
        }
    }

    fun updateFromFile(uri: Uri) {
        viewModelScope.launch {
            val bin = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() }
            sendFirmware(bin)
        }
    }

    private suspend fun sendFirmware(bin: ByteArray?) {
        // an ESP32 app image starts with 0xE9 and fits the 1.25 MB OTA slot
        if (bin == null || bin.size < 64_000 || bin.size > 1_310_720 || bin[0] != 0xE9.toByte()) { otaStatus = str(R.string.ota_bad_file); return }
        stopAll()
        otaStatus = str(R.string.ota_sending)
        otaStatus = when (val r = robot.updateFirmware(bin)) {
            OtaResult.Ok -> str(R.string.ota_done)
            OtaResult.NotSupported -> str(R.string.ota_not_supported)
            is OtaResult.Failed -> str(R.string.ota_failed, r.why)
        }
    }

    // ---------------- privacy ----------------
    /** Removes everything this app stored on the phone and starts setup again. */
    fun deleteAllData() {
        stopAll(); stopTimer()
        robot.forget()
        reminderStore.clear()
        settings.clearAll(ctx)
        CrashLog.clear(ctx)
        chat.clear(); ai.clearHistory(); program.clear()
        following = false; peekaboo = false
        tracker.stop()
        robotName = settings.robotName; ownerName = settings.ownerName; eyeColor = settings.eyeColor; faceArea = settings.faceArea
        provider = settings.provider; apiKey = ""; model = settings.model
        greet = settings.greet; flipFollow = settings.flipFollow; kidsMode = settings.kidsMode; advanced = settings.advanced
        aiOff = settings.aiOff; aiTier = settings.aiTier; voiceRate = settings.voiceRate; voice.rate = voiceRate
        reminders = emptyList()
        applyAi()
        screen = Screen.ONBOARD
        setLanguage(settings.lang)
    }

    override fun onCleared() {
        beat.stop()
        super.onCleared()
    }
}
