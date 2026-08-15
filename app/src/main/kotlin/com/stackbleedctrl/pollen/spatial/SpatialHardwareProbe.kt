package com.stackbleedctrl.pollen.spatial

import android.content.Context
import android.content.pm.PackageManager

data class SpatialHardwareSnapshot(
    val cameraAvailable: Boolean,
    val depthCapabilityAdvertised: Boolean,
    val arCapabilityAdvertised: Boolean
)

interface SpatialHardwareProbe {
    fun snapshot(): SpatialHardwareSnapshot
}

fun interface FeatureLookup {
    fun hasFeature(name: String): Boolean
}

class FeatureBackedSpatialHardwareProbe(
    private val features: FeatureLookup
) : SpatialHardwareProbe {
    override fun snapshot(): SpatialHardwareSnapshot = SpatialHardwareSnapshot(
        cameraAvailable = features.hasFeature(FEATURE_CAMERA_ANY),
        depthCapabilityAdvertised = features.hasFeature(FEATURE_CAMERA_DEPTH),
        arCapabilityAdvertised = features.hasFeature(FEATURE_CAMERA_AR)
    )

    companion object {
        const val FEATURE_CAMERA_ANY = "android.hardware.camera.any"
        const val FEATURE_CAMERA_DEPTH = "android.hardware.camera.depth"
        const val FEATURE_CAMERA_AR = "android.hardware.camera.ar"
    }
}

/** Read-only Android feature query. It never opens camera hardware. */
class AndroidSpatialHardwareProbe(
    context: Context
) : SpatialHardwareProbe {
    private val delegate = FeatureBackedSpatialHardwareProbe(
        FeatureLookup { feature -> context.packageManager.hasSystemFeature(feature) }
    )

    override fun snapshot(): SpatialHardwareSnapshot = delegate.snapshot()
}
