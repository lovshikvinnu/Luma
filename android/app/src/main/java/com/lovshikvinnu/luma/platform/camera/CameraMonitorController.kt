package com.lovshikvinnu.luma.platform.camera

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.lovshikvinnu.luma.domain.vision.CameraStatus
import com.lovshikvinnu.luma.domain.vision.VisionConfig
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import com.lovshikvinnu.luma.platform.diagnostics.LumaDiagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Owns CameraX binding and MediaPipe FaceLandmarker resources outside Compose UI.
 *
 * Uses ImageAnalysis only (never attaches a continuous Preview) and releases all camera
 * and landmarker resources immediately on stop().
 */
class CameraMonitorController(
    private val context: Context,
    private val config: VisionConfig = VisionConfig(),
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)

    private val _snapshot = MutableStateFlow(VisionSnapshot())
    val snapshot: StateFlow<VisionSnapshot> = _snapshot.asStateFlow()

    private val cameraLifecycleOwner = object : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private var landmarkerRunner: FaceLandmarkerRunner? = null
    private var analyzer: BlinkFrameAnalyzer? = null
    private var analysisExecutor: ExecutorService? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    @Volatile
    private var activeSession = false

    init {
        runOnMainThread {
            cameraLifecycleOwner.registry.currentState = Lifecycle.State.CREATED
        }
    }

    fun start() {
        runOnMainThread {
            if (activeSession) return@runOnMainThread
            activeSession = true
            LumaDiagnostics.i("LumaCamera", "start requested")
            _snapshot.value = VisionSnapshot(cameraStatus = CameraStatus.STARTING)

            val providerFuture = ProcessCameraProvider.getInstance(appContext)
            providerFuture.addListener(
                {
                    if (!activeSession) return@addListener
                    try {
                        val provider = providerFuture.get()
                        bindCameraPipeline(provider)
                    } catch (t: Throwable) {
                        failAndRelease(
                            status = CameraStatus.ERROR,
                            message = t.message ?: "Unable to initialize camera provider",
                        )
                    }
                },
                mainExecutor,
            )
        }
    }

    fun stop() {
        runOnMainThread {
            val currentStatus = _snapshot.value.cameraStatus
            if (!activeSession &&
                (currentStatus == CameraStatus.ERROR || currentStatus == CameraStatus.UNAVAILABLE)
            ) {
                return@runOnMainThread
            }
            activeSession = false
            LumaDiagnostics.i("LumaCamera", "stop requested")
            releaseResources(
                VisionSnapshot(cameraStatus = CameraStatus.STOPPED),
            )
        }
    }

    private fun bindCameraPipeline(provider: ProcessCameraProvider) {
        if (!activeSession) return

        val hasFrontCamera = try {
            provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        } catch (_: Throwable) {
            false
        }
        if (!hasFrontCamera) {
            failAndRelease(
                status = CameraStatus.UNAVAILABLE,
                message = "Front camera is unavailable on this device.",
            )
            return
        }

        val runner = FaceLandmarkerRunner(appContext, config.faceDetection)
        try {
            runner.open()
        } catch (t: Throwable) {
            runner.close()
            failAndRelease(
                status = CameraStatus.ERROR,
                message = t.message ?: "Failed to initialize MediaPipe Face Landmarker.",
            )
            return
        }

        val frameAnalyzer = BlinkFrameAnalyzer(
            landmarkerRunner = runner,
            config = config,
            onSnapshot = { nextSnapshot ->
                if (activeSession) {
                    _snapshot.value = nextSnapshot
                }
            },
            onError = { message ->
                failAndRelease(
                    status = CameraStatus.ERROR,
                    message = message,
                )
            },
        )
        frameAnalyzer.resetSession()

        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "LumaBlinkAnalyzer").apply { isDaemon = true }
        }

        val resolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(config.targetWidth, config.targetHeight),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                ),
            )
            .build()

        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(resolutionSelector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()

        analysis.setAnalyzer(executor, frameAnalyzer)

        try {
            provider.unbindAll()
            cameraLifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
            provider.bindToLifecycle(
                cameraLifecycleOwner,
                CameraSelector.DEFAULT_FRONT_CAMERA,
                analysis,
            )

            cameraProvider = provider
            imageAnalysis = analysis
            landmarkerRunner = runner
            analyzer = frameAnalyzer
            analysisExecutor = executor
            LumaDiagnostics.i("LumaCamera", "CameraX ImageAnalysis bound ${config.targetWidth}x${config.targetHeight}")
            _snapshot.value = VisionSnapshot(cameraStatus = CameraStatus.ACTIVE)
        } catch (t: Throwable) {
            analysis.clearAnalyzer()
            provider.unbindAll()
            cameraLifecycleOwner.registry.currentState = Lifecycle.State.CREATED
            frameAnalyzer.releaseBuffers()
            runner.close()
            executor.shutdownNow()
            failAndRelease(
                status = CameraStatus.ERROR,
                message = t.message ?: "Failed to bind front camera for monitoring.",
            )
        }
    }

    private fun failAndRelease(status: CameraStatus, message: String) {
        runOnMainThread {
            LumaDiagnostics.w("LumaCamera", "failAndRelease status=$status msg=$message")
            activeSession = false
            releaseResources(
                VisionSnapshot(
                    cameraStatus = status,
                    errorMessage = message,
                ),
            )
        }
    }

    private fun releaseResources(terminalSnapshot: VisionSnapshot) {
        analyzer?.markStopped()
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null

        cameraProvider?.unbindAll()
        cameraProvider = null

        if (cameraLifecycleOwner.registry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            cameraLifecycleOwner.registry.currentState = Lifecycle.State.CREATED
        }

        val executor = analysisExecutor
        analysisExecutor = null
        val runner = landmarkerRunner
        landmarkerRunner = null
        val activeAnalyzer = analyzer
        analyzer = null

        if (executor != null) {
            executor.execute {
                activeAnalyzer?.releaseBuffers()
                runner?.close()
            }
            executor.shutdown()
        } else {
            activeAnalyzer?.releaseBuffers()
            runner?.close()
        }

        _snapshot.value = terminalSnapshot
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
