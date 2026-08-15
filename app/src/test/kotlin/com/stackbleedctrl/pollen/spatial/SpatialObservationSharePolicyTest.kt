package com.stackbleedctrl.pollen.spatial

import org.junit.Assert.assertEquals
import org.junit.Test

class SpatialObservationSharePolicyTest {
    @Test
    fun `capture readiness does not imply share consent`() {
        assertEquals(
            SpatialObservationShareDecision.SHARE_CONSENT_REQUIRED,
            SpatialObservationSharePolicy.decide(
                captureReadiness = SpatialMeshReadiness.PREVIEW_READY,
                explicitShareConsent = false,
                trustedRouteAvailable = true,
                observedAtMs = 1_000L,
                nowMs = 1_000L
            )
        )
    }

    @Test
    fun `share requires trusted route`() {
        assertEquals(
            SpatialObservationShareDecision.TRUSTED_ROUTE_REQUIRED,
            SpatialObservationSharePolicy.decide(
                captureReadiness = SpatialMeshReadiness.PREVIEW_READY,
                explicitShareConsent = true,
                trustedRouteAvailable = false,
                observedAtMs = 1_000L,
                nowMs = 1_000L
            )
        )
    }

    @Test
    fun `stale observation is rejected`() {
        assertEquals(
            SpatialObservationShareDecision.STALE_OR_INVALID_OBSERVATION,
            SpatialObservationSharePolicy.decide(
                captureReadiness = SpatialMeshReadiness.PREVIEW_READY,
                explicitShareConsent = true,
                trustedRouteAvailable = true,
                observedAtMs = 1_000L,
                nowMs = 20_000L
            )
        )
    }
}
