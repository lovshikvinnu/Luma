package com.lovshikvinnu.luma.domain.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisionStateStoreTest {

    @Test
    fun resetPreservingErrorRetainsErrorAndUnavailableSnapshots() {
        val store = VisionStateStore()

        store.update(
            VisionSnapshot(
                cameraStatus = CameraStatus.ERROR,
                errorMessage = "Camera initialization failed",
            ),
        )
        store.resetPreservingError()
        assertEquals(CameraStatus.ERROR, store.snapshot.value.cameraStatus)
        assertEquals("Camera initialization failed", store.snapshot.value.errorMessage)

        store.update(
            VisionSnapshot(
                cameraStatus = CameraStatus.UNAVAILABLE,
                errorMessage = "Front camera unavailable",
            ),
        )
        store.resetPreservingError()
        assertEquals(CameraStatus.UNAVAILABLE, store.snapshot.value.cameraStatus)
        assertEquals("Front camera unavailable", store.snapshot.value.errorMessage)

        store.update(VisionSnapshot(cameraStatus = CameraStatus.ACTIVE, totalBlinks = 3))
        store.resetPreservingError()
        assertEquals(CameraStatus.STOPPED, store.snapshot.value.cameraStatus)
        assertNull(store.snapshot.value.errorMessage)
    }

    @Test
    fun resetToStoppedClearsPreservedErrorOnExplicitRetry() {
        val store = VisionStateStore()
        store.update(
            VisionSnapshot(
                cameraStatus = CameraStatus.ERROR,
                errorMessage = "Previous error",
            ),
        )

        store.resetToStopped()
        assertEquals(CameraStatus.STOPPED, store.snapshot.value.cameraStatus)
        assertNull(store.snapshot.value.errorMessage)
    }
}
