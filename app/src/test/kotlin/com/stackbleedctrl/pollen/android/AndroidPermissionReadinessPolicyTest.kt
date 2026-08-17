package com.stackbleedctrl.pollen.android

import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidPermissionReadinessPolicyTest {
    @Test
    fun locationNeedsGrantBeforeServiceStateCanBeCalledReady() {
        assertEquals(
            AndroidPermissionReadinessPolicy.Readiness.PERMISSION_REQUIRED,
            AndroidPermissionReadinessPolicy.locationReadiness(false, false, true)
        )
        assertEquals(
            AndroidPermissionReadinessPolicy.Readiness.SERVICE_DISABLED,
            AndroidPermissionReadinessPolicy.locationReadiness(true, false, false)
        )
        assertEquals(
            AndroidPermissionReadinessPolicy.Readiness.READY,
            AndroidPermissionReadinessPolicy.locationReadiness(true, false, true)
        )
    }

    @Test
    fun android12PlusBluetoothRequiresRuntimeScanAndConnectGrants() {
        assertEquals(
            AndroidPermissionReadinessPolicy.Readiness.PERMISSION_REQUIRED,
            AndroidPermissionReadinessPolicy.nearbyBluetoothReadiness(34, false, true, true)
        )
        assertEquals(
            AndroidPermissionReadinessPolicy.Readiness.READY,
            AndroidPermissionReadinessPolicy.nearbyBluetoothReadiness(34, true, true, true)
        )
    }

    @Test
    fun preAndroid12DoesNotInventModernBluetoothRuntimeGrantRequirement() {
        assertEquals(
            AndroidPermissionReadinessPolicy.Readiness.READY,
            AndroidPermissionReadinessPolicy.nearbyBluetoothReadiness(30, false, false, true)
        )
    }
}
