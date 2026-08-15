package com.stackbleedctrl.pollen.future

import org.junit.Assert.assertEquals
import org.junit.Test

class TelemetrySessionPolicyTest {
    @Test fun `untrusted source fails closed`() {
        assertEquals(TelemetrySessionState.BLOCKED, TelemetrySessionPolicy.evaluate(true, true, true, false).state)
    }

    @Test fun `background cannot remain active`() {
        assertEquals(TelemetrySessionState.READY, TelemetrySessionPolicy.evaluate(true, false, true, true).state)
    }

    @Test fun `trusted foreground source can be observed`() {
        assertEquals(TelemetrySessionState.ACTIVE, TelemetrySessionPolicy.evaluate(true, true, true, true).state)
    }
}
