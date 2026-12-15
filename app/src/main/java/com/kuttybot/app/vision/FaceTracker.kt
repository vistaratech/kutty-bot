package com.kuttybot.app.vision

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/** Where your face is, seen by the phone's front camera (the robot's eyes). */
data class FaceSeen(
    val x: Float,       // -1 (robot's left) .. 1 (robot's right)
    val y: Float,       // -1 top .. 1 bottom
    val size: Float,    // face width / image width (bigger = closer)
    val at: Long
)

class FaceTracker(private val ctx: Context) {
    var flipX = false
    private val _face = MutableStateFlow<FaceSeen?>(null)
    val face: StateFlow<FaceSeen?> = _face
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    private var provider: ProcessCameraProvider? = null
    private val exec = Executors.newSingleThreadExecutor()
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.12f)
            .build()
    )

    fun start(owner: LifecycleOwner) {
        if (_running.value) return
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val p = future.get()
            provider = p
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(exec) { proxy -> analyze(proxy) }
            try {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                _running.value = true
            } catch (e: Exception) {
                _running.value = false
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    fun stop() {
        provider?.unbindAll()
        _running.value = false
        _face.value = null
    }

    val isRunning: Boolean get() = _running.value

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    private fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        if (media == null) { proxy.close(); return }
        val rot = proxy.imageInfo.rotationDegrees
        val w = if (rot == 90 || rot == 270) proxy.height else proxy.width
        val h = if (rot == 90 || rot == 270) proxy.width else proxy.height
        val img = InputImage.fromMediaImage(media, rot)
        detector.process(img)
            .addOnSuccessListener { faces ->
                val f = faces.maxByOrNull { it.boundingBox.width() }
                if (f != null) {
                    val b = f.boundingBox
                    // analysis frames are not mirrored: image right = robot's right (Settings has a flip switch if your phone differs)
                    val x = ((b.exactCenterX() / w) * 2f - 1f) * (if (flipX) -1f else 1f)
                    val y = (b.exactCenterY() / h) * 2f - 1f
                    _face.value = FaceSeen(x, y, b.width().toFloat() / w, System.currentTimeMillis())
                }
            }
            .addOnCompleteListener { proxy.close() }
    }
}
