package com.lovshikvinnu.luma.platform.camera

import android.graphics.Bitmap
import android.media.Image
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.core.impl.TagBundle
import androidx.camera.core.impl.utils.ExifData
import com.lovshikvinnu.luma.domain.vision.VisionConfig
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class BlinkFrameAnalyzerTest {

    private class FakePlaneProxy(
        private val byteBuffer: ByteBuffer,
        private val stride: Int,
        private val pixelStrideValue: Int = 4,
    ) : ImageProxy.PlaneProxy {
        override fun getRowStride(): Int = stride
        override fun getPixelStride(): Int = pixelStrideValue
        override fun getBuffer(): ByteBuffer = byteBuffer
    }

    private class FakeImageInfo(private val rotation: Int = 0) : ImageInfo {
        override fun getTagBundle(): TagBundle = TagBundle.emptyBundle()
        override fun getTimestamp(): Long = 0L
        override fun getRotationDegrees(): Int = rotation
        override fun populateExifData(exifBuilder: ExifData.Builder) = Unit
    }

    private class FakeImageProxy(
        private val frameWidth: Int,
        private val frameHeight: Int,
        private val framePlanes: Array<ImageProxy.PlaneProxy>,
        private val rotationDegrees: Int = 0,
    ) : ImageProxy {
        var closeCount: Int = 0
            private set

        override fun close() {
            closeCount += 1
        }

        override fun getCropRect() = throw UnsupportedOperationException()
        override fun setCropRect(rect: android.graphics.Rect?) = Unit
        override fun getFormat(): Int = android.graphics.PixelFormat.RGBA_8888
        override fun getHeight(): Int = frameHeight
        override fun getWidth(): Int = frameWidth
        override fun getPlanes(): Array<ImageProxy.PlaneProxy> = framePlanes
        override fun getImageInfo(): ImageInfo = FakeImageInfo(rotationDegrees)
        override fun getImage(): Image? = null
    }

    private fun validFrame(width: Int = 4, height: Int = 4): FakeImageProxy {
        val buf = ByteBuffer.allocateDirect(width * height * 4)
        return FakeImageProxy(
            frameWidth = width,
            frameHeight = height,
            framePlanes = arrayOf(FakePlaneProxy(buf, stride = width * 4)),
        )
    }

    @Test
    fun bitmapAllocationFailureTriggersOnErrorClosesImageProxyAndResetsProcessingFlag() {
        val snapshots = mutableListOf<VisionSnapshot>()
        val errors = mutableListOf<String>()
        var timeMs = 0L
        var allocCalls = 0

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = FaceLandmarkerRunner(
                context = android.app.Application(),
                config = VisionConfig().faceDetection,
            ),
            config = VisionConfig(),
            onSnapshot = { snapshots.add(it) },
            onError = { errors.add(it) },
            clockMs = { timeMs },
            bitmapAllocator = { _, _ ->
                allocCalls += 1
                throw OutOfMemoryError("Simulated bitmap allocation failure")
            },
        )

        val frame1 = validFrame()
        analyzer.analyze(frame1)

        assertEquals(1, allocCalls)
        assertEquals(1, frame1.closeCount)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("Simulated bitmap allocation failure"))
        assertTrue(snapshots.isEmpty())

        // Subsequent frames while stopped must still close ImageProxy without duplicate errors.
        val frame2 = validFrame()
        timeMs += 500L
        analyzer.analyze(frame2)
        assertEquals(1, frame2.closeCount)
        assertEquals(1, errors.size)
        assertEquals(1, allocCalls)

        // Resetting session proves isProcessing was properly cleared in finally.
        analyzer.resetSession()
        val frame3 = validFrame()
        timeMs += 500L
        analyzer.analyze(frame3)
        assertEquals(2, allocCalls)
        assertEquals(1, frame3.closeCount)
        assertEquals(2, errors.size)
    }

    @Test
    fun truncatedRgbaBufferTriggersOnErrorAndClosesImageProxy() {
        val snapshots = mutableListOf<VisionSnapshot>()
        val errors = mutableListOf<String>()

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = FaceLandmarkerRunner(
                context = android.app.Application(),
                config = VisionConfig().faceDetection,
            ),
            config = VisionConfig(),
            onSnapshot = { snapshots.add(it) },
            onError = { errors.add(it) },
            clockMs = { 0L },
            bitmapAllocator = { _, _ -> Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888) },
        )

        val undersizedFrame = FakeImageProxy(
            frameWidth = 4,
            frameHeight = 4,
            framePlanes = arrayOf(FakePlaneProxy(ByteBuffer.allocateDirect(8), stride = 16)),
        )

        analyzer.analyze(undersizedFrame)

        assertEquals(1, undersizedFrame.closeCount)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("RGBA buffer too small"))
        assertTrue(snapshots.isEmpty())
    }

    @Test
    fun missingRgbaPlaneTriggersOnErrorAndClosesImageProxy() {
        val errors = mutableListOf<String>()

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = FaceLandmarkerRunner(
                context = android.app.Application(),
                config = VisionConfig().faceDetection,
            ),
            config = VisionConfig(),
            onSnapshot = {},
            onError = { errors.add(it) },
            clockMs = { 0L },
            bitmapAllocator = { _, _ -> null },
        )

        val emptyPlanesFrame = FakeImageProxy(
            frameWidth = 4,
            frameHeight = 4,
            framePlanes = emptyArray(),
        )

        analyzer.analyze(emptyPlanesFrame)

        assertEquals(1, emptyPlanesFrame.closeCount)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("missing RGBA plane"))
    }
}
