package com.lovshikvinnu.luma.platform.camera

import android.media.Image
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.core.impl.TagBundle
import androidx.camera.core.impl.utils.ExifData
import com.lovshikvinnu.luma.domain.vision.EyeAspectRatio
import com.lovshikvinnu.luma.domain.vision.Point2D
import com.lovshikvinnu.luma.domain.vision.VisionConfig
import com.lovshikvinnu.luma.domain.vision.VisionSnapshot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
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

    private fun validFrame(
        width: Int = 4,
        height: Int = 4,
        rotationDegrees: Int = 0,
    ): FakeImageProxy {
        val buf = ByteBuffer.allocateDirect(width * height * 4)
        return FakeImageProxy(
            frameWidth = width,
            frameHeight = height,
            framePlanes = arrayOf(FakePlaneProxy(buf, stride = width * 4)),
            rotationDegrees = rotationDegrees,
        )
    }

    private fun buildNormalizedEyeLandmarks(
        rawWidth: Int,
        rawHeight: Int,
        eyeWidthPx: Double = 60.0,
        eyeOpeningPx: Double = 18.0,
    ): List<Point2D> {
        val list = MutableList(478) { Point2D(0.0, 0.0) }
        val hw = eyeWidthPx / 2.0
        val vo = eyeOpeningPx / 2.0
        val template = listOf(
            Point2D(-hw, 0.0),
            Point2D(-hw / 2.0, -vo),
            Point2D(hw / 2.0, -vo),
            Point2D(hw, 0.0),
            Point2D(hw / 2.0, vo),
            Point2D(-hw / 2.0, vo),
        )
        val cx = rawWidth / 2.0
        val cy = rawHeight / 2.0

        fun assign(indices: IntArray, xOffset: Double) {
            indices.forEachIndexed { i, lmIdx ->
                list[lmIdx] = Point2D(
                    (cx + xOffset + template[i].x) / rawWidth,
                    (cy + template[i].y) / rawHeight,
                )
            }
        }
        assign(EyeAspectRatio.LEFT_EYE_INDICES, -80.0)
        assign(EyeAspectRatio.RIGHT_EYE_INDICES, 80.0)
        return list
    }

    @Test
    fun directBufferAllocationFailureTriggersOnErrorClosesImageProxyAndResetsProcessingFlag() {
        val snapshots = mutableListOf<VisionSnapshot>()
        val errors = mutableListOf<String>()
        var timeMs = 0L
        var allocCalls = 0

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = { snapshots.add(it) },
            onError = { errors.add(it) },
            clockMs = { timeMs },
            directBufferAllocator = {
                allocCalls += 1
                throw OutOfMemoryError("Simulated direct buffer allocation failure")
            },
            eyeDetector = { _, _, _, _, _ -> null },
        )

        val frame1 = validFrame()
        analyzer.analyze(frame1)

        assertEquals(1, allocCalls)
        assertEquals(1, frame1.closeCount)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("Simulated direct buffer allocation failure"))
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
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = { snapshots.add(it) },
            onError = { errors.add(it) },
            clockMs = { 0L },
            directBufferAllocator = { ByteBuffer.allocateDirect(it) },
            eyeDetector = { _, _, _, _, _ -> null },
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
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = {},
            onError = { errors.add(it) },
            clockMs = { 0L },
            directBufferAllocator = { ByteBuffer.allocateDirect(it) },
            eyeDetector = { _, _, _, _, _ -> null },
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

    @Test
    fun nonDirectBufferFromAllocatorTriggersOnErrorAndClosesImageProxy() {
        val errors = mutableListOf<String>()

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = {},
            onError = { errors.add(it) },
            clockMs = { 0L },
            directBufferAllocator = { ByteBuffer.allocate(it) },
            eyeDetector = { _, _, _, _, _ -> null },
        )

        val frame = validFrame()
        analyzer.analyze(frame)

        assertEquals(1, frame.closeCount)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("direct"))
    }

    @Test
    fun invalidRowStrideTriggersOnErrorAndClosesImageProxy() {
        val errors = mutableListOf<String>()

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = {},
            onError = { errors.add(it) },
            clockMs = { 0L },
            directBufferAllocator = { ByteBuffer.allocateDirect(it) },
            eyeDetector = { _, _, _, _, _ -> null },
        )

        val badStrideFrame = FakeImageProxy(
            frameWidth = 4,
            frameHeight = 4,
            framePlanes = arrayOf(FakePlaneProxy(ByteBuffer.allocateDirect(64), stride = 12)),
        )
        analyzer.analyze(badStrideFrame)

        assertEquals(1, badStrideFrame.closeCount)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("Invalid RGBA row stride"))
    }

    @Test
    fun inferenceExceptionTriggersOnErrorAndClosesImageProxy() {
        val errors = mutableListOf<String>()

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = {},
            onError = { errors.add(it) },
            clockMs = { 0L },
            directBufferAllocator = { ByteBuffer.allocateDirect(it) },
            eyeDetector = { _, _, _, _, _ -> throw IllegalStateException("MediaPipe failure") },
        )

        val frame = validFrame()
        analyzer.analyze(frame)

        assertEquals(1, frame.closeCount)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("MediaPipe failure"))
    }

    @Test
    fun directByteBufferIsReusedAcrossFramesReallocatedOnSizeChangeAndClearedOnRelease() {
        var timeMs = 0L
        var allocCount = 0
        val seenBuffers = mutableListOf<ByteBuffer>()

        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = {},
            onError = {},
            clockMs = { timeMs },
            directBufferAllocator = { capacity ->
                allocCount += 1
                ByteBuffer.allocateDirect(capacity)
            },
            eyeDetector = { buffer, _, _, _, _ ->
                seenBuffers.add(buffer)
                null
            },
        )

        val f1 = validFrame(width = 4, height = 4)
        analyzer.analyze(f1)
        assertEquals(1, f1.closeCount)

        timeMs += 500L
        val f2 = validFrame(width = 4, height = 4)
        analyzer.analyze(f2)
        assertEquals(1, f2.closeCount)

        assertEquals(1, allocCount)
        assertEquals(2, seenBuffers.size)
        assertSame(seenBuffers[0], seenBuffers[1])
        assertEquals(64, seenBuffers[0].capacity())
        assertTrue(seenBuffers[0].isDirect)

        // Dimension change reallocates to exact width * height * 4 capacity.
        timeMs += 500L
        val f3 = validFrame(width = 6, height = 4)
        analyzer.analyze(f3)
        assertEquals(1, f3.closeCount)
        assertEquals(2, allocCount)
        assertEquals(3, seenBuffers.size)
        assertNotSame(seenBuffers[1], seenBuffers[2])
        assertEquals(96, seenBuffers[2].capacity())

        // Release clears cached buffer; resetting session allocates fresh buffer on next frame.
        analyzer.releaseBuffers()
        analyzer.resetSession()
        timeMs += 500L
        val f4 = validFrame(width = 6, height = 4)
        analyzer.analyze(f4)
        assertEquals(1, f4.closeCount)
        assertEquals(3, allocCount)
        assertNotSame(seenBuffers[2], seenBuffers[3])
    }

    @Test
    fun stridePaddedRgbaRowsPackIntoExactCapacityBufferInOrder() {
        val capturedBytes = ByteArray(16)
        val analyzer = BlinkFrameAnalyzer(
            landmarkerRunner = null,
            config = VisionConfig(),
            onSnapshot = {},
            onError = { error -> throw AssertionError("Unexpected error: $error") },
            clockMs = { 0L },
            directBufferAllocator = { ByteBuffer.allocateDirect(it) },
            eyeDetector = { buffer, width, height, _, _ ->
                assertEquals(2, width)
                assertEquals(2, height)
                assertEquals(16, buffer.capacity())
                assertEquals(0, buffer.position())
                assertEquals(16, buffer.remaining())
                buffer.duplicate().get(capturedBytes)
                null
            },
        )

        // 2x2 RGBA with rowStride = 12 (8 pixel bytes + 4 padding bytes per row)
        val raw = ByteBuffer.allocateDirect(24)
        val row0 = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 99, 99, 99, 99)
        val row1 = byteArrayOf(11, 12, 13, 14, 15, 16, 17, 18, 88, 88, 88, 88)
        raw.put(row0)
        raw.put(row1)
        raw.rewind()

        val paddedFrame = FakeImageProxy(
            frameWidth = 2,
            frameHeight = 2,
            framePlanes = arrayOf(FakePlaneProxy(raw, stride = 12)),
        )
        analyzer.analyze(paddedFrame)

        assertEquals(1, paddedFrame.closeCount)
        assertArrayEquals(
            byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 11, 12, 13, 14, 15, 16, 17, 18),
            capturedBytes,
        )
    }

    @Test
    fun openClosedOpenBlinkSequenceIncrementsCounterInPortrait270AndLandscape0() {
        for (rotation in listOf(270, 0)) {
            var timeMs = 1_000L
            val openingSequence = ArrayDeque(
                listOf(
                    18.0, // open -> EAR = 0.30
                    4.8,  // closed 1 -> EAR = 0.08
                    4.8,  // closed 2 -> EAR = 0.08 (meets minConsecutiveClosedFrames = 2)
                    18.0, // reopen -> EAR = 0.30 (blink complete at ~200ms)
                ),
            )
            val snapshots = mutableListOf<VisionSnapshot>()
            val errors = mutableListOf<String>()

            val analyzer = BlinkFrameAnalyzer(
                landmarkerRunner = null,
                config = VisionConfig(),
                onSnapshot = { snapshots.add(it) },
                onError = { errors.add(it) },
                clockMs = { timeMs },
                directBufferAllocator = { ByteBuffer.allocateDirect(it) },
                eyeDetector = { _, width, height, rot, _ ->
                    val opening = openingSequence.removeFirst()
                    val normalized = buildNormalizedEyeLandmarks(
                        rawWidth = width,
                        rawHeight = height,
                        eyeWidthPx = 60.0,
                        eyeOpeningPx = opening,
                    )
                    EyeAspectRatio.extractEyeLandmarks(
                        normalizedLandmarks = normalized,
                        rawFrameWidth = width,
                        rawFrameHeight = height,
                        rotationDegrees = rot,
                    )
                },
            )

            repeat(4) {
                val frame = validFrame(width = 640, height = 480, rotationDegrees = rotation)
                analyzer.analyze(frame)
                assertEquals(1, frame.closeCount)
                timeMs += 100L
            }

            assertTrue("Unexpected errors for rotation=$rotation: $errors", errors.isEmpty())
            assertEquals(4, snapshots.size)
            assertNotNull(snapshots[0].currentEar)
            assertEquals(0.30, snapshots[0].currentEar!!, 1e-6)
            assertEquals(0.08, snapshots[1].currentEar!!, 1e-6)
            assertEquals(0.08, snapshots[2].currentEar!!, 1e-6)
            assertEquals(0.30, snapshots[3].currentEar!!, 1e-6)
            assertEquals(1, snapshots[3].totalBlinks)
        }
    }
}
