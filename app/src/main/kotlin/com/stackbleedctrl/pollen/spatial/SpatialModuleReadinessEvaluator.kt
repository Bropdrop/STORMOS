package com.stackbleedctrl.pollen.spatial

data class SpatialModuleReadinessSnapshot(
    val hardware: SpatialHardwareSnapshot,
    val readiness: SpatialMeshReadiness
)

object SpatialModuleReadinessEvaluator {
    fun evaluate(
        hardware: SpatialHardwareSnapshot,
        cameraPermissionGranted: Boolean,
        explicitCaptureConsent: Boolean
    ): SpatialModuleReadinessSnapshot = SpatialModuleReadinessSnapshot(
        hardware = hardware,
        readiness = SpatialMeshActivationPolicy.evaluate(
            cameraHardwareAvailable = hardware.cameraAvailable,
            cameraPermissionGranted = cameraPermissionGranted,
            explicitCaptureConsent = explicitCaptureConsent
        )
    )
}
