package com.stackbleedctrl.pollen.vehicle

import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleTelemetryValidationTest {
    @Test
    fun `valid observation is accepted`() {
        assertEquals(
            TelemetryValidity.VALID,
            VehicleTelemetryValidation.validate(
                VehicleTelemetrySnapshot(
                    sourceId = "phone-sensors",
                    speedMetersPerSecond = 12.5,
                    headingDegrees = 359.9,
                    batteryOrFuelPercent = 74,
                    observedAtMs = 100L
                )
            )
        )
    }

    @Test
    fun `negative speed is rejected`() {
        assertEquals(
            TelemetryValidity.INVALID_SPEED,
            VehicleTelemetryValidation.validate(
                VehicleTelemetrySnapshot("source", speedMetersPerSecond = -0.1, observedAtMs = 1L)
            )
        )
    }

    @Test
    fun `heading 360 is rejected`() {
        assertEquals(
            TelemetryValidity.INVALID_HEADING,
            VehicleTelemetryValidation.validate(
                VehicleTelemetrySnapshot("source", headingDegrees = 360.0, observedAtMs = 1L)
            )
        )
    }
}
