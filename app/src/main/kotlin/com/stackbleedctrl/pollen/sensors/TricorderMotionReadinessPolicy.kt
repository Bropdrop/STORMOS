package com.stackbleedctrl.pollen.sensors

enum class TricorderMotionReadiness {
    UNSUPPORTED,
    PARTIAL,
    READY
}

/**
 * Conservative readiness for motion-based Tricorder features.
 *
 * Accelerometer is the minimum viable motion sensor. Gyroscope and magnetometer
 * enrich orientation/heading quality, but their absence must remain visible
 * rather than being silently treated as full readiness.
 */
object TricorderMotionReadinessPolicy {
    fun evaluate(snapshot: DeviceMotionCapabilitySnapshot): TricorderMotionReadiness = when {
        !snapshot.accelerometerAvailable -> TricorderMotionReadiness.UNSUPPORTED
        snapshot.gyroscopeAvailable && snapshot.magnetometerAvailable -> TricorderMotionReadiness.READY
        else -> TricorderMotionReadiness.PARTIAL
    }
}
