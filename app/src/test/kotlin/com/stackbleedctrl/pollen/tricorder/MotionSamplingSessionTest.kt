package com.stackbleedctrl.pollen.tricorder

import com.stackbleedctrl.pollen.sensors.TricorderMotionReadiness
import org.junit.Assert.assertEquals
import org.junit.Test

class MotionSamplingSessionTest {
    @Test fun `disabled stays idle`() {
        assertEquals(MotionSamplingState.IDLE, MotionSamplingSession.evaluate(TricorderMotionReadiness.READY, false, true).state)
    }

    @Test fun `unsupported sensor set blocks`() {
        assertEquals(MotionSamplingState.BLOCKED, MotionSamplingSession.evaluate(TricorderMotionReadiness.UNSUPPORTED, true, true).state)
    }

    @Test fun `background never samples`() {
        assertEquals(MotionSamplingState.READY, MotionSamplingSession.evaluate(TricorderMotionReadiness.READY, true, false).state)
    }

    @Test fun `foreground user enabled partial sensor set may sample`() {
        assertEquals(MotionSamplingState.ACTIVE, MotionSamplingSession.evaluate(TricorderMotionReadiness.PARTIAL, true, true).state)
    }
}
