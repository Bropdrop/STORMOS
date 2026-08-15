package com.stackbleedctrl.pollen.robotics

data class RoboticsTelemetrySnapshot(
    val sourceId: String,
    val connected: Boolean,
    val batteryPercent: Int? = null,
    val linkQualityPercent: Int? = null,
    val statusText: String? = null,
    val observedAtMs: Long
)

/**
 * Read-only by construction: adapters can expose observation data, but this
 * interface intentionally has no movement, actuator, mission, or command method.
 */
fun interface RoboticsTelemetrySource {
    fun readSnapshot(): RoboticsTelemetrySnapshot
}
