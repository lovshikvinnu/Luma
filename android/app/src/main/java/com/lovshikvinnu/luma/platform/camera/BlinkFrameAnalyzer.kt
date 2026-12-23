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
class BlinkFrameAnalyzer internal constructor(
    private val landmarkerRunner: FaceLandmarkerRunner,
    private val config: VisionConfig,
    private val onSnapshot: (VisionSnapshot) -> Unit,
    private val onError: (String) -> Unit,
    private val clockMs: () -> Long,
    private val bitmapAllocator: (Int, Int) -> Bitmap?,
) : ImageAnalysis.Analyzer {

    constructor(
        landmarkerRunner: FaceLandmarkerRunner,
        config: VisionConfig,
        onSnapshot: (VisionSnapshot) -> Unit,
        onError: (String) -> Unit,
    ) : this(
        landmarkerRunner = landmarkerRunner,
        config = config,
        onSnapshot = onSnapshot,
        onError = onError,
        clockMs = { SystemClock.elapsedRealtime() },
        bitmapAllocator = { width, height ->
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        },
    )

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
        val nowMs = clockMs()
        val nowS = nowMs / 1000.0
        if (!rateGate.shouldRunInference(nowS)) {
            return
        }

        val bitmap = try {
            copyRgbaToReusableBitmap(imageProxy)
        } catch (t: Throwable) {
            reportFatalError(t.message ?: "Failed to prepare camera frame for blink detection")
            return
        }

        val rotationDegrees = try {
            imageProxy.imageInfo.rotationDegrees
        } catch (t: Throwable) {
            reportFatalError(t.message ?: "Failed to read camera frame orientation")
            return
        }

        val eyeLandmarks = try {
            if (stopped.get() || !landmarkerRunner.isOpen) return
            landmarkerRunner.detectEyes(
                bitmap = bitmap,
                rotationDegrees = rotationDegrees,
                timestampMs = nowMs,
            )
        } catch (t: Throwable) {
            reportFatalError(t.message ?: "Face landmark inference failed")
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
                    lastBlinkTimestampS = blinkStateTracker.lastBlinkTimestampS,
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
                    lastBlinkTimestampS = blinkStateTracker.lastBlinkTimestampS,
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
                lastBlinkTimestampS = blinkStateTracker.lastBlinkTimestampS,
            ),
        )
    }

    private fun reportFatalError(message: String) {
        if (stopped.compareAndSet(false, true)) {
            onError(message)
        }
    }

    private fun copyRgbaToReusableBitmap(imageProxy: ImageProxy): Bitmap {
        val plane = imageProxy.planes.firstOrNull()
            ?: throw IllegalStateException("Camera frame missing RGBA plane")
        val width = imageProxy.width
        val height = imageProxy.height
        require(width > 0 && height > 0) {
            "Invalid camera frame dimensions: ${width}x$height"
        }

        val expectedRowBytes = width * 4
        val rowStride = plane.rowStride
        require(rowStride >= expectedRowBytes) {
            "Invalid RGBA row stride $rowStride for width $width"
        }

        val buffer = plane.buffer
        buffer.rewind()
        val minRequiredBufferBytes = rowStride * (height - 1) + expectedRowBytes
        require(buffer.remaining() >= minRequiredBufferBytes) {
            "RGBA buffer too small: ${buffer.remaining()} < $minRequiredBufferBytes"
        }

        val bitmap = reusableBitmap?.takeIf {
            !it.isRecycled && it.width == width && it.height == height
        } ?: (
            bitmapAllocator(width, height)
                ?: throw IllegalStateException("Unable to allocate RGBA frame bitmap")
            ).also {
            reusableBitmap?.recycle()
            reusableBitmap = it
        }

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
