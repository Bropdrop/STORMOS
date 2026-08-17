package com.stackbleedctrl.pollen.oslayer

enum class ForegroundServiceReadiness {
    READY,
    BLUETOOTH_PERMISSION_REQUIRED,
    NOTIFICATION_PERMISSION_REQUIRED
}

/**
 * Pure Android policy for starting POLLEN's connected-device foreground service.
 *
 * Notification permission is surfaced separately on Android 13+ because the
 * service can still start without POST_NOTIFICATIONS, but the user-visible
 * operational state is degraded. Bluetooth permissions are hard readiness
 * requirements for the Nearby/connected-device role on Android 12+.
 */
object ForegroundServiceReadinessPolicy {
    fun evaluate(
        sdkInt: Int,
        bluetoothScanGranted: Boolean,
        bluetoothConnectGranted: Boolean,
        notificationGranted: Boolean
    ): ForegroundServiceReadiness {
        if (sdkInt >= 31 && (!bluetoothScanGranted || !bluetoothConnectGranted)) {
            return ForegroundServiceReadiness.BLUETOOTH_PERMISSION_REQUIRED
        }
        if (sdkInt >= 33 && !notificationGranted) {
            return ForegroundServiceReadiness.NOTIFICATION_PERMISSION_REQUIRED
        }
        return ForegroundServiceReadiness.READY
    }
}
