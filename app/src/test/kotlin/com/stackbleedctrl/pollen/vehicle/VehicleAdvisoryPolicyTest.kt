package com.stackbleedctrl.pollen.vehicle

import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleAdvisoryPolicyTest {
    @Test fun `local telemetry and spacing advice remain advisory`() {
        assertEquals(
            VehicleAuthorityDecision.ALLOWED_ADVISORY,
            VehicleAdvisoryPolicy.decide(VehicleAction.COMPUTE_SPACING_ADVICE, false)
        )
    }

    @Test fun `convoy broadcast requires trusted route`() {
        assertEquals(
            VehicleAuthorityDecision.TRUSTED_ROUTE_REQUIRED,
            VehicleAdvisoryPolicy.decide(VehicleAction.BROADCAST_CONVOY_STATUS, false)
        )
    }

    @Test fun `trusted route allows convoy status broadcast`() {
        assertEquals(
            VehicleAuthorityDecision.ALLOWED_ADVISORY,
            VehicleAdvisoryPolicy.decide(VehicleAction.BROADCAST_CONVOY_STATUS, true)
        )
    }

    @Test fun `vehicle actuator control is always blocked`() {
        assertEquals(
            VehicleAuthorityDecision.BLOCKED_VEHICLE_CONTROL,
            VehicleAdvisoryPolicy.decide(VehicleAction.CONTROL_STEERING_OR_THROTTLE, true)
        )
    }
}
