package com.lovshikvinnu.luma.platform.camera

import android.content.Context
import com.google.mediapipe.framework.image.ByteBufferImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.lovshikvinnu.luma.domain.vision.EyeAspectRatio
import com.lovshikvinnu.luma.domain.vision.EyeLandmarks
import com.lovshikvinnu.luma.domain.vision.FaceDetectionConfig
import com.lovshikvinnu.luma.domain.vision.Point2D
import java.nio.ByteBuffer

/**
 * Thin Android wrapper around MediaPipe FaceLandmarker in VIDEO mode.
 * Uses ByteBufferImageBuilder so no Android Bitmaps are allocated or recycled per frame.
 */
class FaceLandmarkerRunner(
    private val context: Context,
    private val config: FaceDetectionConfig,
) {
    private var landmarker: FaceLandmarker? = null
    private var lastTimestampMs: Long = -1L

    val isOpen: Boolean
        get() = landmarker != null

    fun open() {
        if (landmarker != null) return

        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(config.modelAssetName)
            .build()

        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.VIDEO)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(config.minFaceDetectionConfidence)
            .setMinFacePresenceConfidence(config.minFacePresenceConfidence)
            .setMinTrackingConfidence(config.minTrackingConfidence)
            .build()

        landmarker = FaceLandmarker.createFromOptions(context.applicationContext, options)
        lastTimestampMs = -1L
    }

    fun detectEyes(
        rgbaBuffer: ByteBuffer,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        timestampMs: Long,
    ): EyeLandmarks? {
        val activeLandmarker = landmarker
            ?: error("FaceLandmarkerRunner must be opened before calling detectEyes")

        require(rgbaBuffer.isDirect) { "RGBA buffer must be a direct ByteBuffer" }
        val expectedCapacity = width * height * 4
        require(rgbaBuffer.capacity() == expectedCapacity) {
            "RGBA buffer capacity ${rgbaBuffer.capacity()} does not match expected $expectedCapacity"
        }
        rgbaBuffer.rewind()

        val monotonicTs = if (timestampMs <= lastTimestampMs) {
            lastTimestampMs + 1L
        } else {
            timestampMs
        }
        lastTimestampMs = monotonicTs

        val imageOptions = ImageProcessingOptions.builder()
            .setRotationDegrees(rotationDegrees)
            .build()

        val mpImage = ByteBufferImageBuilder(
            rgbaBuffer,
            width,
            height,
            MPImage.IMAGE_FORMAT_RGBA,
        ).build()

        val result = try {
            activeLandmarker.detectForVideo(mpImage, imageOptions, monotonicTs)
        } finally {
            mpImage.close()
        }

        val normalizedFace = result.faceLandmarks().firstOrNull() ?: return null
        val points = normalizedFace.map { landmark ->
            Point2D(landmark.x().toDouble(), landmark.y().toDouble())
        }

        return EyeAspectRatio.extractEyeLandmarks(
            normalizedLandmarks = points,
            rawFrameWidth = width,
            rawFrameHeight = height,
            rotationDegrees = rotationDegrees,
        )
    }

    fun close() {
        val active = landmarker ?: return
        landmarker = null
        lastTimestampMs = -1L
        active.close()
    }
}
