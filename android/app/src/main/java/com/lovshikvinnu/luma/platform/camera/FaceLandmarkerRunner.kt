package com.lovshikvinnu.luma.platform.camera

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.lovshikvinnu.luma.domain.vision.EyeAspectRatio
import com.lovshikvinnu.luma.domain.vision.EyeLandmarks
import com.lovshikvinnu.luma.domain.vision.FaceDetectionConfig
import com.lovshikvinnu.luma.domain.vision.Point2D

/**
 * Thin Android wrapper around MediaPipe FaceLandmarker in VIDEO mode.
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
        bitmap: Bitmap,
        rotationDegrees: Int,
        timestampMs: Long,
    ): EyeLandmarks? {
        val activeLandmarker = landmarker
            ?: error("FaceLandmarkerRunner must be opened before calling detectEyes")

        val monotonicTs = if (timestampMs <= lastTimestampMs) {
            lastTimestampMs + 1L
        } else {
            timestampMs
        }
        lastTimestampMs = monotonicTs

        val imageOptions = ImageProcessingOptions.builder()
            .setRotationDegrees(rotationDegrees)
            .build()

        val mpImage = BitmapImageBuilder(bitmap).build()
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
            rawFrameWidth = bitmap.width,
            rawFrameHeight = bitmap.height,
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
