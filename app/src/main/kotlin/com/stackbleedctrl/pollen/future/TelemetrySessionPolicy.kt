package com.stackbleedctrl.pollen.future

enum class TelemetrySessionState { IDLE, READY, ACTIVE, BLOCKED }

data class TelemetrySessionDecision(val state: TelemetrySessionState, val reason: String)

/** Shared lifecycle gate for observation-only robotics and vehicle telemetry. */
object TelemetrySessionPolicy {
    fun evaluate(
        userEnabled: Boolean,
        foreground: Boolean,
        sourceAvailable: Boolean,
        trustedSource: Boolean
    ): TelemetrySessionDecision = when {
        !userEnabled -> TelemetrySessionDecision(TelemetrySessionState.IDLE, "user_disabled")
        !sourceAvailable -> TelemetrySessionDecision(TelemetrySessionState.BLOCKED, "source_unavailable")
        !trustedSource -> TelemetrySessionDecision(TelemetrySessionState.BLOCKED, "source_untrusted")
        !foreground -> TelemetrySessionDecision(TelemetrySessionState.READY, "foreground_required")
        else -> TelemetrySessionDecision(TelemetrySessionState.ACTIVE, "read_only_observation_allowed")
    }
}
