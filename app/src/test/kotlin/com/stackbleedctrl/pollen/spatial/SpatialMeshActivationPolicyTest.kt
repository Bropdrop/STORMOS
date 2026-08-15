package com.stackbleedctrl.pollen.spatial

import org.junit.Assert.assertEquals
import org.junit.Test

class SpatialMeshActivationPolicyTest {
    @Test fun `unsupported hardware fails closed`() {
        assertEquals(SpatialMeshReadiness.UNSUPPORTED, SpatialMeshActivationPolicy.evaluate(false, true, true))
    }

    @Test fun `camera permission is required`() {
        assertEquals(SpatialMeshReadiness.PERMISSION_REQUIRED, SpatialMeshActivationPolicy.evaluate(true, false, true))
    }

    @Test fun `capture consent is required even after permission`() {
        assertEquals(SpatialMeshReadiness.CONSENT_REQUIRED, SpatialMeshActivationPolicy.evaluate(true, true, false))
    }

    @Test fun `all gates produce preview readiness only`() {
        assertEquals(SpatialMeshReadiness.PREVIEW_READY, SpatialMeshActivationPolicy.evaluate(true, true, true))
    }
}
