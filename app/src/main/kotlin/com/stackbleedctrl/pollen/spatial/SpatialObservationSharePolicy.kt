package com.stackbleedctrl.pollen.spatial

import com.stackbleedctrl.pollen.future.ObservationFreshness
import com.stackbleedctrl.pollen.future.ObservationFreshnessPolicy

enum class SpatialObservationShareDecision {
    ALLOWED,
    CAPTURE_NOT_READY,
    SHARE_CONSENT_REQUIRED,
    TRUSTED_ROUTE_REQUIRED,
    STALE_OR_INVALID_OBSERVATION
}

object SpatialObservationSharePolicy {
    fun decide(
        captureReadiness: SpatialMeshReadiness,
        explicitShareConsent: Boolean,
        trustedRouteAvailable: Boolean,
        observedAtMs: Long,
        nowMs: Long
    ): SpatialObservationShareDecision {
        if (captureReadiness != SpatialMeshReadiness.PREVIEW_READY) {
            return SpatialObservationShareDecision.CAPTURE_NOT_READY
        }
        if (!explicitShareConsent) return SpatialObservationShareDecision.SHARE_CONSENT_REQUIRED
        if (!trustedRouteAvailable) return SpatialObservationShareDecision.TRUSTED_ROUTE_REQUIRED
        if (ObservationFreshnessPolicy.classify(observedAtMs, nowMs) != ObservationFreshness.FRESH) {
            return SpatialObservationShareDecision.STALE_OR_INVALID_OBSERVATION
        }
        return SpatialObservationShareDecision.ALLOWED
    }
}
