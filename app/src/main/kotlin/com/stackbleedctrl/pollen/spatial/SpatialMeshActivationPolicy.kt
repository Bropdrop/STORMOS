package com.stackbleedctrl.pollen.spatial

enum class SpatialMeshReadiness {
    UNSUPPORTED,
    PERMISSION_REQUIRED,
    CONSENT_REQUIRED,
    PREVIEW_READY
}

/**
 * Spatial Mesh may become active only when device capability, runtime permission,
 * and explicit user consent are all present. PREVIEW_READY means local capture
 * may be enabled by a future implementation; it does not imply shared mapping,
 * ARCore, depth fusion, or autonomous interpretation.
 */
object SpatialMeshActivationPolicy {
    fun evaluate(
        cameraHardwareAvailable: Boolean,
        cameraPermissionGranted: Boolean,
        explicitCaptureConsent: Boolean
    ): SpatialMeshReadiness = when {
        !cameraHardwareAvailable -> SpatialMeshReadiness.UNSUPPORTED
        !cameraPermissionGranted -> SpatialMeshReadiness.PERMISSION_REQUIRED
        !explicitCaptureConsent -> SpatialMeshReadiness.CONSENT_REQUIRED
        else -> SpatialMeshReadiness.PREVIEW_READY
    }
}
