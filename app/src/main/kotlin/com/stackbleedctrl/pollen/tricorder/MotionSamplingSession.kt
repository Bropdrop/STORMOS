package com.stackbleedctrl.pollen.tricorder

import com.stackbleedctrl.pollen.sensors.TricorderMotionReadiness

enum class MotionSamplingState { IDLE, READY, ACTIVE, BLOCKED }

data class MotionSamplingDecision(
    val state: MotionSamplingState,
    val reason: String
)

/**
 * Pure lifecycle policy for future SensorManager listener wiring.
 * Sampling is deliberately foreground-only and user-enabled.
 */
object MotionSamplingSession {
    fun evaluate(
        readiness: TricorderMotionReadiness,
        userEnabled: Boolean,
        foreground: Boolean
    ): MotionSamplingDecision = when {
        !userEnabled -> MotionSamplingDecision(MotionSamplingState.IDLE, "user_disabled")
        readiness == TricorderMotionReadiness.UNSUPPORTED ->
            MotionSamplingDecision(MotionSamplingState.BLOCKED, "sensor_unsupported")
        !foreground -> MotionSamplingDecision(MotionSamplingState.READY, "foreground_required")
        else -> MotionSamplingDecision(MotionSamplingState.ACTIVE, "bounded_foreground_sampling_allowed")
    }
}
