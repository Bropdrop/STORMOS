package com.stackbleedctrl.pollen.vehicle

enum class TelemetryValidity {
    VALID,
    INVALID_SOURCE,
    INVALID_SPEED,
    INVALID_HEADING,
    INVALID_ENERGY_PERCENT,
    INVALID_TIMESTAMP
}

object VehicleTelemetryValidation {
    fun validate(snapshot: VehicleTelemetrySnapshot): TelemetryValidity {
        if (snapshot.sourceId.isBlank()) return TelemetryValidity.INVALID_SOURCE
        if (snapshot.speedMetersPerSecond != null && snapshot.speedMetersPerSecond < 0.0) {
            return TelemetryValidity.INVALID_SPEED
        }
        if (snapshot.headingDegrees != null && snapshot.headingDegrees !in 0.0..<360.0) {
            return TelemetryValidity.INVALID_HEADING
        }
        if (snapshot.batteryOrFuelPercent != null && snapshot.batteryOrFuelPercent !in 0..100) {
            return TelemetryValidity.INVALID_ENERGY_PERCENT
        }
        if (snapshot.observedAtMs < 0L) return TelemetryValidity.INVALID_TIMESTAMP
        return TelemetryValidity.VALID
    }
}
