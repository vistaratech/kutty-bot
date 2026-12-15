package com.kuttybot.app.i18n

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/**
 * App languages. UI text lives in res/values-<code>/strings.xml.
 * To add a language: add an entry here, a values-<code> folder and a command pack in LanguagePacks.kt.
 */
enum class Lang(val code: String, val nativeName: String) {
    EN("en", "English"),
    TA("ta", "தமிழ்"),       // UI and robot lines are in Tanglish (Tamil in English letters)
    HI("hi", "हिन्दी"),
    ES("es", "Español");

    val locale: Locale get() = Locale.forLanguageTag(code)

    /** Speech recogniser language tag. Uses the phone's own region when it speaks the same language. */
    fun sttTag(device: Locale = Locale.getDefault()): String = when (this) {
        TA -> "ta-IN"
        HI -> "hi-IN"
        EN -> if (device.language == "en" && device.country.isNotEmpty()) "en-${device.country}" else "en-IN"
        ES -> if (device.language == "es" && device.country.isNotEmpty()) "es-${device.country}" else "es-ES"
    }

    /** Voice used for Latin-script text in this language (Tanglish is read best by an Indian English voice). */
    fun ttsLocale(device: Locale = Locale.getDefault()): Locale = when (this) {
        TA -> Locale.forLanguageTag("en-IN")
        HI -> Locale.forLanguageTag("hi-IN")
        EN, ES -> Locale.forLanguageTag(sttTag(device))
    }

    /** Name of the language, in English, for the AI prompt. */
    val englishName: String get() = when (this) { EN -> "English"; TA -> "Tamil"; HI -> "Hindi"; ES -> "Spanish" }

    companion object {
        fun of(code: String?): Lang? = entries.firstOrNull { it.code == code }
        fun deviceDefault(device: Locale = Locale.getDefault()): Lang = of(device.language) ?: EN
    }
}

object LocaleHelper {
    /** A context whose resources use [lang], whatever the phone language is. */
    fun wrap(base: Context, lang: Lang): Context {
        val conf = Configuration(base.resources.configuration)
        conf.setLocale(lang.locale)
        conf.setLocales(LocaleList(lang.locale))
        return base.createConfigurationContext(conf)
    }
}
