package com.stackbleedctrl.pollen.robotics

enum class RoboticsTelemetryGateDecision {
    ALLOWED_READ_ONLY,
    BLOCKED_NO_TRUSTED_LINK,
    BLOCKED_INVALID_TELEMETRY
}

object RoboticsTelemetryGate {
    fun decide(
        trustedControlLink: Boolean,
        snapshot: RoboticsTelemetrySnapshot
    ): RoboticsTelemetryGateDecision {
        if (!trustedControlLink) return RoboticsTelemetryGateDecision.BLOCKED_NO_TRUSTED_LINK
        if (RoboticsTelemetryValidation.validate(snapshot) != RoboticsTelemetryValidity.VALID) {
            return RoboticsTelemetryGateDecision.BLOCKED_INVALID_TELEMETRY
        }
        return RoboticsTelemetryGateDecision.ALLOWED_READ_ONLY
    }
}
