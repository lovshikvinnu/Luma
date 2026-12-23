package com.lovshikvinnu.luma.domain.vision

/**
 * Internal performance and detection configuration matching Windows default_config.json.
 * Kept internal rather than user-facing to keep the UI minimal.
 */
data class FaceDetectionConfig(
    val modelAssetName: String = "face_landmarker.task",
    val minFaceDetectionConfidence: Float = 0.5f,
    val minFacePresenceConfidence: Float = 0.5f,
    val minTrackingConfidence: Float = 0.5f,
    val activeInferenceFps: Double = 13.5,
    val noFaceInferenceFps: Double = 4.0,
) {
    init {
        require(minFaceDetectionConfidence > 0f && minFaceDetectionConfidence <= 1f) {
            "minFaceDetectionConfidence must be in (0, 1]"
        }
        require(minFacePresenceConfidence > 0f && minFacePresenceConfidence <= 1f) {
            "minFacePresenceConfidence must be in (0, 1]"
        }
        require(minTrackingConfidence > 0f && minTrackingConfidence <= 1f) {
            "minTrackingConfidence must be in (0, 1]"
        }
        require(activeInferenceFps > 0.0) { "activeInferenceFps must be > 0" }
        require(noFaceInferenceFps > 0.0 && noFaceInferenceFps <= activeInferenceFps) {
            "noFaceInferenceFps must be in (0, activeInferenceFps]"
        }
    }
}

data class BlinkDetectionConfig(
    val earThreshold: Double = 0.21,
    val earHysteresis: Double = 0.02,
    val minBlinkDurationS: Double = 0.05,
    val maxBlinkDurationS: Double = 0.5,
    val minConsecutiveClosedFrames: Int = 2,
) {
    init {
        require(earThreshold > 0.0 && earThreshold < 1.0) {
            "earThreshold must be in (0, 1), got $earThreshold"
        }
        require(earHysteresis >= 0.0 && earThreshold + earHysteresis < 1.0) {
            "earHysteresis invalid with earThreshold $earThreshold: $earHysteresis"
        }
        require(minBlinkDurationS > 0.0) {
            "minBlinkDurationS must be > 0, got $minBlinkDurationS"
        }
        require(maxBlinkDurationS > minBlinkDurationS) {
            "maxBlinkDurationS must exceed minBlinkDurationS"
        }
        require(minConsecutiveClosedFrames >= 1) {
            "minConsecutiveClosedFrames must be >= 1, got $minConsecutiveClosedFrames"
        }
    }
}

data class VisionConfig(
    val targetWidth: Int = 640,
    val targetHeight: Int = 480,
    val faceDetection: FaceDetectionConfig = FaceDetectionConfig(),
    val blinkDetection: BlinkDetectionConfig = BlinkDetectionConfig(),
)

enum class CameraStatus {
    STOPPED,
    STARTING,
    ACTIVE,
    UNAVAILABLE,
    ERROR,
}

data class VisionSnapshot(
    val cameraStatus: CameraStatus = CameraStatus.STOPPED,
    val faceDetected: Boolean = false,
    val totalBlinks: Int = 0,
    val timeSinceLastBlinkS: Double = 0.0,
    val timerPaused: Boolean = true,
    val currentEar: Double? = null,
    val leftEar: Double? = null,
    val rightEar: Double? = null,
    val lastBlinkTimestampS: Double? = null,
    val errorMessage: String? = null,
)
