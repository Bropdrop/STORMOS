package com.stackbleedctrl.pollen.robotics

enum class RoboticsTelemetryValidity {
    VALID,
    INVALID_SOURCE,
    INVALID_BATTERY_PERCENT,
    INVALID_LINK_QUALITY,
    INVALID_TIMESTAMP
}

object RoboticsTelemetryValidation {
    fun validate(snapshot: RoboticsTelemetrySnapshot): RoboticsTelemetryValidity {
        if (snapshot.sourceId.isBlank()) return RoboticsTelemetryValidity.INVALID_SOURCE
        if (snapshot.batteryPercent != null && snapshot.batteryPercent !in 0..100) {
            return RoboticsTelemetryValidity.INVALID_BATTERY_PERCENT
        }
        if (snapshot.linkQualityPercent != null && snapshot.linkQualityPercent !in 0..100) {
            return RoboticsTelemetryValidity.INVALID_LINK_QUALITY
        }
        if (snapshot.observedAtMs < 0L) return RoboticsTelemetryValidity.INVALID_TIMESTAMP
        return RoboticsTelemetryValidity.VALID
    }
}
