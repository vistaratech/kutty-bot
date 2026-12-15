package com.kuttybot.app.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Hears the beat of music playing nearby (energy onset detection on the microphone).
 * Audio is analysed in memory only and never stored or sent anywhere.
 */
class BeatDetector {
    private var job: Job? = null

    /** Pure part, unit tested: feed frame energies, get true on a beat. */
    class Onset(private val history: Int = 43, private val sensitivity: Float = 1.45f, private val minGapFrames: Int = 6) {
        private val energies = ArrayDeque<Float>()
        private var sinceBeat = 1000
        fun feed(energy: Float): Boolean {
            sinceBeat++
            val avg = if (energies.isEmpty()) energy else energies.sum() / energies.size
            energies.addLast(energy)
            if (energies.size > history) energies.removeFirst()
            val beat = energies.size >= history / 2 && energy > avg * sensitivity && energy > 1e-4f && sinceBeat >= minGapFrames
            if (beat) sinceBeat = 0
            return beat
        }
    }

    /** Needs RECORD_AUDIO (the caller asks first). Returns false if the mic is busy or missing. */
    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, onBeat: () -> Unit): Boolean {
        stop()
        val rate = 22050
        val frame = 1024   // ~46 ms
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, frame * 4))
        } catch (e: Exception) { return false }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
        job = scope.launch(Dispatchers.Default) {
            val buf = ShortArray(frame)
            val onset = Onset()
            try {
                rec.startRecording()
                while (isActive) {
                    val n = rec.read(buf, 0, frame)
                    if (n <= 0) continue
                    var sum = 0.0
                    for (i in 0 until n) { val s = buf[i] / 32768.0; sum += s * s }
                    if (onset.feed(sqrt(sum / n).toFloat())) launch(Dispatchers.Main) { onBeat() }
                }
            } catch (e: Exception) {
            } finally {
                try { rec.stop() } catch (e: Exception) { }
                rec.release()
            }
        }
        return true
    }

    fun stop() { job?.cancel(); job = null }
}
