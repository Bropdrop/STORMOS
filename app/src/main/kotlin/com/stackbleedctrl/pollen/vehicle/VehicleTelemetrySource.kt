package com.stackbleedctrl.pollen.vehicle

data class VehicleTelemetrySnapshot(
    val sourceId: String,
    val speedMetersPerSecond: Double? = null,
    val headingDegrees: Double? = null,
    val batteryOrFuelPercent: Int? = null,
    val observedAtMs: Long
)

/**
 * Observation-only vehicle seam. There are deliberately no steering, throttle,
 * braking, gear, ignition, or actuator methods in this contract.
 */
fun interface VehicleTelemetrySource {
    fun readSnapshot(): VehicleTelemetrySnapshot
}
