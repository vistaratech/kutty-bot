package com.kuttybot.app.data

import android.content.Context
import android.content.SharedPreferences
import com.kuttybot.app.brain.AiProvider
import com.kuttybot.app.brain.AiTier
import com.kuttybot.app.i18n.Lang

/**
 * Everything the app remembers. Normal settings go to "kutty" (included in the phone backup);
 * the AI key and robot owner codes go to "kutty_secure" (excluded from backup, see res/xml).
 */
class Settings(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("kutty", Context.MODE_PRIVATE)
    private val s: SharedPreferences = ctx.getSharedPreferences("kutty_secure", Context.MODE_PRIVATE)

    init { migrate() }

    /** Version 1 kept the language as a Tamil on/off switch and the API key in plain text. */
    private fun migrate() {
        if (!p.contains("lang") && p.contains("tamil")) {
            p.edit().putString("lang", if (p.getBoolean("tamil", true)) Lang.TA.code else Lang.EN.code).remove("tamil").apply()
        }
        val oldKey = p.getString("key", null)
        if (!oldKey.isNullOrEmpty()) {
            s.edit().putString("key_enc", SecureStore.encrypt(oldKey)).apply()
            p.edit().remove("key").apply()
        }
        // a v1 install already went through setup by hand
        if (!p.contains("onboarded") && p.contains("name")) p.edit().putBoolean("onboarded", true).apply()
    }

    private fun str(k: String, d: String) = p.getString(k, d) ?: d
    private fun put(block: SharedPreferences.Editor.() -> Unit) = p.edit().apply(block).apply()

    var lang: Lang
        get() = Lang.of(p.getString("lang", null)) ?: Lang.deviceDefault()
        set(v) = put { putString("lang", v.code) }
    var robotName: String
        get() = str("name", "Kutty")
        set(v) = put { putString("name", v) }
    var ownerName: String
        get() = str("owner", "")
        set(v) = put { putString("owner", v) }
    var eyeColor: Long
        get() = p.getLong("eye", 0xFFFFC857)
        set(v) = put { putLong("eye", v) }
    var faceArea: Float
        get() = p.getFloat("faceArea", 0.48f)
        set(v) = put { putFloat("faceArea", v) }
    var provider: AiProvider
        get() = runCatching { AiProvider.valueOf(str("provider", "NONE")) }.getOrDefault(AiProvider.NONE)
        set(v) = put { putString("provider", v.name) }
    var model: String
        get() = str("model", "")
        set(v) = put { putString("model", v) }
    var aiTier: AiTier
        get() = runCatching { AiTier.valueOf(str("tier", "FAST")) }.getOrDefault(AiTier.FAST)
        set(v) = put { putString("tier", v.name) }
    /** Robot voice speed for text-to-speech (1.0 = the phone's normal speed). */
    var voiceRate: Float
        get() = p.getFloat("voiceRate", 1.15f)
        set(v) = put { putFloat("voiceRate", v) }
    var greet: Boolean                       // camera greeting is opt-in
        get() = p.getBoolean("greet", false)
        set(v) = put { putBoolean("greet", v) }
    var flipFollow: Boolean
        get() = p.getBoolean("flip", false)
        set(v) = put { putBoolean("flip", v) }
    /** The user tapped "Off" for the AI brain (so the built-in key is not used either). */
    var aiOff: Boolean
        get() = p.getBoolean("aiOff", false)
        set(v) = put { putBoolean("aiOff", v) }
    var kidsMode: Boolean
        get() = p.getBoolean("kids", true)
        set(v) = put { putBoolean("kids", v) }
    var advanced: Boolean
        get() = p.getBoolean("advanced", false)
        set(v) = put { putBoolean("advanced", v) }
    var onboarded: Boolean
        get() = p.getBoolean("onboarded", false)
        set(v) = put { putBoolean("onboarded", v) }
    var lastRobot: String?
        get() = p.getString("robot", null)
        set(v) = put { if (v == null) remove("robot") else putString("robot", v) }
    var lastRobotName: String
        get() = str("robotBle", "KuttyBot")
        set(v) = put { putString("robotBle", v) }
    var program: String
        get() = str("program", "")
        set(v) = put { putString("program", v) }

    var apiKey: String
        get() = SecureStore.decrypt(s.getString("key_enc", null))
        set(v) { s.edit().putString("key_enc", SecureStore.encrypt(v.trim())).apply() }

    /** Owner code for a robot (by BLE address). It proves to the robot that this phone may drive it. */
    fun ownerCode(address: String): String? = s.getString("oc_$address", null)
    fun setOwnerCode(address: String, code: String) { s.edit().putString("oc_$address", code.trim().uppercase()).apply() }
    fun forgetOwnerCode(address: String) { s.edit().remove("oc_$address").apply() }

    /** "Delete all my data": settings, keys, codes, reminders and the program. */
    fun clearAll(ctx: Context) {
        p.edit().clear().apply()
        s.edit().clear().apply()
        ctx.getSharedPreferences("kutty_reminders", Context.MODE_PRIVATE).edit().clear().apply()
        SecureStore.deleteKey()
    }
}
