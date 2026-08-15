package com.stackbleedctrl.pollen.spatial

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialHardwareProbeTest {
    @Test
    fun `feature probe reports only advertised capabilities`() {
        val advertised = setOf(
            FeatureBackedSpatialHardwareProbe.FEATURE_CAMERA_ANY,
            FeatureBackedSpatialHardwareProbe.FEATURE_CAMERA_DEPTH
        )
        val probe = FeatureBackedSpatialHardwareProbe(
            FeatureLookup { it in advertised }
        )

        val snapshot = probe.snapshot()

        assertTrue(snapshot.cameraAvailable)
        assertTrue(snapshot.depthCapabilityAdvertised)
        assertFalse(snapshot.arCapabilityAdvertised)
    }

    @Test
    fun `no feature advertisement remains fully unavailable`() {
        val snapshot = FeatureBackedSpatialHardwareProbe(
            FeatureLookup { false }
        ).snapshot()

        assertFalse(snapshot.cameraAvailable)
        assertFalse(snapshot.depthCapabilityAdvertised)
        assertFalse(snapshot.arCapabilityAdvertised)
    }
}
