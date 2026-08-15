package com.stackbleedctrl.pollen.sensors

import org.junit.Assert.assertEquals
import org.junit.Test

class TricorderMotionReadinessPolicyTest {
    @Test
    fun `no accelerometer is unsupported`() {
        assertEquals(
            TricorderMotionReadiness.UNSUPPORTED,
            TricorderMotionReadinessPolicy.evaluate(
                DeviceMotionCapabilitySnapshot(false, true, true)
            )
        )
    }

    @Test
    fun `accelerometer without full orientation sensors is partial`() {
        assertEquals(
            TricorderMotionReadiness.PARTIAL,
            TricorderMotionReadinessPolicy.evaluate(
                DeviceMotionCapabilitySnapshot(true, true, false)
            )
        )
    }

    @Test
    fun `full motion sensor set is ready`() {
        assertEquals(
            TricorderMotionReadiness.READY,
            TricorderMotionReadinessPolicy.evaluate(
                DeviceMotionCapabilitySnapshot(true, true, true)
            )
        )
    }
}
