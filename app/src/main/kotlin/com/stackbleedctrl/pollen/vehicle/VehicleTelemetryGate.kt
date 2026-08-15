package com.stackbleedctrl.pollen.vehicle

enum class VehicleTelemetryGateDecision {
    ALLOWED_ADVISORY_INPUT,
    BLOCKED_INVALID_TELEMETRY
}

object VehicleTelemetryGate {
    fun decide(snapshot: VehicleTelemetrySnapshot): VehicleTelemetryGateDecision =
        if (VehicleTelemetryValidation.validate(snapshot) == TelemetryValidity.VALID) {
            VehicleTelemetryGateDecision.ALLOWED_ADVISORY_INPUT
        } else {
            VehicleTelemetryGateDecision.BLOCKED_INVALID_TELEMETRY
        }
}
