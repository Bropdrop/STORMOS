package com.stackbleedctrl.pollen.oslayer

import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundServiceReadinessPolicyTest {
    @Test
    fun `pre Android 12 does not require modern bluetooth runtime grants`() {
        assertEquals(
            ForegroundServiceReadiness.READY,
            ForegroundServiceReadinessPolicy.evaluate(
                sdkInt = 30,
                bluetoothScanGranted = false,
                bluetoothConnectGranted = false,
                notificationGranted = false
            )
        )
    }

    @Test
    fun `Android 12 requires scan and connect grants`() {
        assertEquals(
            ForegroundServiceReadiness.BLUETOOTH_PERMISSION_REQUIRED,
            ForegroundServiceReadinessPolicy.evaluate(
                sdkInt = 31,
                bluetoothScanGranted = true,
                bluetoothConnectGranted = false,
                notificationGranted = true
            )
        )
    }

    @Test
    fun `Android 13 surfaces notification visibility degradation`() {
        assertEquals(
            ForegroundServiceReadiness.NOTIFICATION_PERMISSION_REQUIRED,
            ForegroundServiceReadinessPolicy.evaluate(
                sdkInt = 33,
                bluetoothScanGranted = true,
                bluetoothConnectGranted = true,
                notificationGranted = false
            )
        )
    }

    @Test
    fun `Android 13 is ready when connected device and notification grants are present`() {
        assertEquals(
            ForegroundServiceReadiness.READY,
            ForegroundServiceReadinessPolicy.evaluate(
                sdkInt = 33,
                bluetoothScanGranted = true,
                bluetoothConnectGranted = true,
                notificationGranted = true
            )
        )
    }
}
