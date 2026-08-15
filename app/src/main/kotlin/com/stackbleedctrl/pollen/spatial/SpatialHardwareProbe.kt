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

class AndroidSpatialHardwareProbe(
    private val context: Context
) : SpatialHardwareProbe {
    override fun snapshot(): SpatialHardwareSnapshot {
        val packageManager = context.packageManager
        return SpatialHardwareSnapshot(
            cameraAvailable = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
            depthCapabilityAdvertised = packageManager.hasSystemFeature("android.hardware.camera.depth"),
            arCapabilityAdvertised = packageManager.hasSystemFeature("android.hardware.camera.ar")
        )
    }
}
