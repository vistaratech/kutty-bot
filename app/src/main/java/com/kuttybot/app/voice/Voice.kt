package com.kuttybot.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.kuttybot.app.i18n.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** Speech-to-text (Android recognizer) + text-to-speech in the app language. Call from the main thread. */
class Voice(private val ctx: Context) {
    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking
    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial

    var lang: Lang = Lang.EN
    /** Speech speed, 1.0 = the phone's normal speed. */
    var rate: Float = 1.15f

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = TextToSpeech(ctx) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _speaking.value = true }
                override fun onDone(utteranceId: String?) { _speaking.value = false }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { _speaking.value = false }
            })
        }
    }

    /** False on phones without a speech service (some regions / brands): the user can still type. */
    val canListen: Boolean get() = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun listen(onText: (String) -> Unit) {
        stopSpeaking()
        if (!canListen) return
        if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(ctx)
        val r = recognizer ?: return
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { _listening.value = true; _partial.value = "" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { _listening.value = false }
            override fun onError(error: Int) { _listening.value = false; _partial.value = "" }
            override fun onResults(results: Bundle?) {
                _listening.value = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _partial.value = ""
                if (text.isNotBlank()) onText(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                _partial.value = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val tag = lang.sttTag()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        r.startListening(intent)
    }

    fun stopListening() { recognizer?.stopListening(); _listening.value = false }

    /** Picks the voice from the script: Tamil -> ta-IN, Devanagari -> hi-IN, Latin -> the app language voice. */
    fun say(text: String) {
        val t = tts ?: return
        if (!ttsReady || text.isBlank()) return
        val wanted = when {
            text.any { it in '஀'..'௿' } -> Locale.forLanguageTag("ta-IN")
            text.any { it in 'ऀ'..'ॿ' } -> Locale.forLanguageTag("hi-IN")
            else -> lang.ttsLocale()
        }
        val res = t.setLanguage(wanted)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) t.setLanguage(Locale.ENGLISH)
        t.setSpeechRate(rate.coerceIn(0.5f, 2.5f))
        t.setPitch(1.25f)   // a little higher: small robot voice
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kutty-${System.nanoTime()}")
    }

    fun stopSpeaking() { tts?.stop(); _speaking.value = false }

    fun release() {
        recognizer?.destroy(); recognizer = null
        tts?.shutdown(); tts = null
    }
}
