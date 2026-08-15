package com.stackbleedctrl.pollen.spatial

import org.junit.Assert.assertEquals
import org.junit.Test

class SpatialModuleReadinessEvaluatorTest {
    @Test
    fun `camera hardware without permission remains permission required`() {
        val result = SpatialModuleReadinessEvaluator.evaluate(
            hardware = SpatialHardwareSnapshot(true, false, false),
            cameraPermissionGranted = false,
            explicitCaptureConsent = false
        )

        assertEquals(SpatialMeshReadiness.PERMISSION_REQUIRED, result.readiness)
    }

    @Test
    fun `permission without explicit capture consent remains consent required`() {
        val result = SpatialModuleReadinessEvaluator.evaluate(
            hardware = SpatialHardwareSnapshot(true, true, false),
            cameraPermissionGranted = true,
            explicitCaptureConsent = false
        )

        assertEquals(SpatialMeshReadiness.CONSENT_REQUIRED, result.readiness)
    }

    @Test
    fun `all gates only reach preview readiness`() {
        val result = SpatialModuleReadinessEvaluator.evaluate(
            hardware = SpatialHardwareSnapshot(true, true, true),
            cameraPermissionGranted = true,
            explicitCaptureConsent = true
        )

        assertEquals(SpatialMeshReadiness.PREVIEW_READY, result.readiness)
    }
}
