package com.stackbleedctrl.pollen.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager

data class DeviceMotionCapabilitySnapshot(
    val accelerometerAvailable: Boolean,
    val gyroscopeAvailable: Boolean,
    val magnetometerAvailable: Boolean
)

interface DeviceMotionCapabilityProbe {
    fun snapshot(): DeviceMotionCapabilitySnapshot
}

/**
 * Read-only Android sensor inventory. This does not register listeners, collect
 * motion samples, request permissions, or persist sensor data.
 */
class AndroidDeviceMotionCapabilityProbe(
    context: Context
) : DeviceMotionCapabilityProbe {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    override fun snapshot(): DeviceMotionCapabilitySnapshot = DeviceMotionCapabilitySnapshot(
        accelerometerAvailable = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
        gyroscopeAvailable = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
        magnetometerAvailable = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
    )
}
