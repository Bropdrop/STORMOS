package com.stackbleedctrl.pollen.android

/**
 * Alpha 10.27: framework-independent readiness rules for Android runtime permissions.
 * Keeps UI/export language conservative when hardware exists but runtime grants are missing.
 */
object AndroidPermissionReadinessPolicy {
    enum class Readiness { READY, PERMISSION_REQUIRED, SERVICE_DISABLED }

    fun locationReadiness(
        fineLocationGranted: Boolean,
        coarseLocationGranted: Boolean,
        locationServiceEnabled: Boolean
    ): Readiness {
        if (!fineLocationGranted && !coarseLocationGranted) return Readiness.PERMISSION_REQUIRED
        if (!locationServiceEnabled) return Readiness.SERVICE_DISABLED
        return Readiness.READY
    }

    fun nearbyBluetoothReadiness(
        sdkInt: Int,
        bluetoothScanGranted: Boolean,
        bluetoothConnectGranted: Boolean,
        bluetoothEnabled: Boolean
    ): Readiness {
        if (sdkInt >= 31 && (!bluetoothScanGranted || !bluetoothConnectGranted)) {
            return Readiness.PERMISSION_REQUIRED
        }
        if (!bluetoothEnabled) return Readiness.SERVICE_DISABLED
        return Readiness.READY
    }
}
