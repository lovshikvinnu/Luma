package com.lovshikvinnu.luma.platform.camera

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.lovshikvinnu.luma.domain.vision.BlinkDetector
import com.lovshikvinnu.luma.domain.vision.BlinkStateTracker
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.EyeAspectRatio
import com.lovshikvinnu.luma.domain.vision.InferenceRateGate
import com.lovshikvinnu.luma.domain.vision.VisionConfig
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single-frame CameraX analyzer running adaptive-rate MediaPipe inference and EAR blink detection.
 *
 * Guarantees ImageProxy closure on every path and prevents concurrent inference.
 */
class BlinkFrameAnalyzer(
    private val landmarkerRunner: FaceLandmarkerRunner,
    private val config: VisionConfig,
    private val onSnapshot: (VisionSnapshot) -> Unit,
    private val onError: (String) -> Unit,
) : ImageAnalysis.Analyzer {

    private val blinkDetector = BlinkDetector(config.blinkDetection)
    private val blinkStateTracker = BlinkStateTracker()
    private val rateGate = InferenceRateGate(
        activeInferenceFps = config.faceDetection.activeInferenceFps,
        noFaceInferenceFps = config.faceDetection.noFaceInferenceFps,
    )

    private val isProcessing = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)

    private var reusableBitmap: Bitmap? = null
    private var packedRgbaBuffer: ByteBuffer? = null

    fun resetSession() {
        stopped.set(false)
        blinkDetector.reset()
        blinkStateTracker.reset()
        rateGate.reset()
    }

    fun markStopped() {
        stopped.set(true)
    }

    fun releaseBuffers() {
        stopped.set(true)
        reusableBitmap?.recycle()
        reusableBitmap = null
        packedRgbaBuffer = null
        blinkDetector.reset()
        blinkStateTracker.reset()
        rateGate.reset()
    }

    override fun analyze(imageProxy: ImageProxy) {
        try {
            if (stopped.get() || !isProcessing.compareAndSet(false, true)) {
                return
            }
            try {
                processFrame(imageProxy)
            } finally {
                isProcessing.set(false)
            }
        } finally {
            imageProxy.close()
        }
    }

    private fun processFrame(imageProxy: ImageProxy) {
        val nowMs = SystemClock.elapsedRealtime()
        val nowS = nowMs / 1000.0
        if (!rateGate.shouldRunInference(nowS)) {
            return
        }

        val bitmap = copyRgbaToReusableBitmap(imageProxy) ?: return
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees

        val eyeLandmarks = try {
            if (stopped.get() || !landmarkerRunner.isOpen) return
            landmarkerRunner.detectEyes(
                bitmap = bitmap,
                rotationDegrees = rotationDegrees,
                timestampMs = nowMs,
            )
        } catch (t: Throwable) {
            if (!stopped.get()) {
                onError(t.message ?: "Face landmark inference failed")
            }
            return
        }

        if (stopped.get()) return

        if (eyeLandmarks == null) {
            rateGate.recordInference(nowS, faceDetected = false)
            blinkDetector.update(ear = null, timestampS = nowS)
            val elapsed = blinkStateTracker.update(timestampS = nowS, faceDetected = false)
            onSnapshot(
                VisionSnapshot(
                    cameraStatus = CameraStatus.ACTIVE,
                    faceDetected = false,
                    totalBlinks = blinkStateTracker.totalBlinks,
                    timeSinceLastBlinkS = elapsed,
                    timerPaused = true,
                ),
            )
            return
        }

        val ears = try {
            EyeAspectRatio.calculateEyeEars(eyeLandmarks)
        } catch (_: IllegalArgumentException) {
            rateGate.recordInference(nowS, faceDetected = false)
            blinkDetector.update(ear = null, timestampS = nowS)
            val elapsed = blinkStateTracker.update(timestampS = nowS, faceDetected = false)
            onSnapshot(
                VisionSnapshot(
                    cameraStatus = CameraStatus.ACTIVE,
                    faceDetected = false,
                    totalBlinks = blinkStateTracker.totalBlinks,
                    timeSinceLastBlinkS = elapsed,
                    timerPaused = true,
                ),
            )
            return
        }

        rateGate.recordInference(nowS, faceDetected = true)
        val blinkEvent = blinkDetector.update(ear = ears.averageEar, timestampS = nowS)
        val elapsed = blinkStateTracker.update(
            timestampS = nowS,
            faceDetected = true,
            blinkEvent = blinkEvent,
        )

        onSnapshot(
            VisionSnapshot(
                cameraStatus = CameraStatus.ACTIVE,
                faceDetected = true,
                totalBlinks = blinkStateTracker.totalBlinks,
                timeSinceLastBlinkS = elapsed,
                timerPaused = false,
                currentEar = ears.averageEar,
                leftEar = ears.leftEar,
                rightEar = ears.rightEar,
            ),
        )
    }

    private fun copyRgbaToReusableBitmap(imageProxy: ImageProxy): Bitmap? {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val width = imageProxy.width
        val height = imageProxy.height
        if (width <= 0 || height <= 0) return null

        val bitmap = reusableBitmap?.takeIf {
            !it.isRecycled && it.width == width && it.height == height
        } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            reusableBitmap?.recycle()
            reusableBitmap = it
        }

        val buffer = plane.buffer
        buffer.rewind()
        val expectedRowBytes = width * 4
        val rowStride = plane.rowStride

        if (rowStride == expectedRowBytes) {
            bitmap.copyPixelsFromBuffer(buffer)
            return bitmap
        }

        val totalBytes = expectedRowBytes * height
        val packed = packedRgbaBuffer?.takeIf { it.capacity() >= totalBytes }
            ?: ByteBuffer.allocateDirect(totalBytes).also { packedRgbaBuffer = it }
        packed.clear()

        val rowBytes = ByteArray(expectedRowBytes)
        for (row in 0 until height) {
            buffer.position(row * rowStride)
            buffer.get(rowBytes, 0, expectedRowBytes)
            packed.put(rowBytes)
        }
        packed.flip()
        bitmap.copyPixelsFromBuffer(packed)
        return bitmap
    }
}
