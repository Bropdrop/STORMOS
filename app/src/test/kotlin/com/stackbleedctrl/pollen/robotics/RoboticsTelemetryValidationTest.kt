package com.stackbleedctrl.pollen.robotics

import org.junit.Assert.assertEquals
import org.junit.Test

class RoboticsTelemetryValidationTest {
    @Test
    fun `valid observation is accepted`() {
        assertEquals(
            RoboticsTelemetryValidity.VALID,
            RoboticsTelemetryValidation.validate(
                RoboticsTelemetrySnapshot(
                    sourceId = "robot-telemetry",
                    connected = true,
                    batteryPercent = 80,
                    linkQualityPercent = 61,
                    observedAtMs = 10L
                )
            )
        )
    }

    @Test
    fun `impossible battery percentage is rejected`() {
        assertEquals(
            RoboticsTelemetryValidity.INVALID_BATTERY_PERCENT,
            RoboticsTelemetryValidation.validate(
                RoboticsTelemetrySnapshot(
                    sourceId = "robot-telemetry",
                    connected = true,
                    batteryPercent = 101,
                    observedAtMs = 10L
                )
            )
        )
    }

    @Test
    fun `impossible link quality is rejected`() {
        assertEquals(
            RoboticsTelemetryValidity.INVALID_LINK_QUALITY,
            RoboticsTelemetryValidation.validate(
                RoboticsTelemetrySnapshot(
                    sourceId = "robot-telemetry",
                    connected = true,
                    linkQualityPercent = -1,
                    observedAtMs = 10L
                )
            )
        )
    }
}
