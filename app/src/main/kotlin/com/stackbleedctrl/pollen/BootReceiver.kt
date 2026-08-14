package com.stackbleedctrl.pollen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Boot/package replacement receiver intentionally remains passive.
 *
 * POLLEN's connected-device foreground service is user-activated. Android
 * background-start rules vary by API level and service type, so boot must not
 * silently turn a dormant installation into an active mesh participant.
 *
 * A future durable "Pollen enabled" preference may use this receiver to
 * schedule a compliant restoration path, but only after that state is stored
 * explicitly and its Android API-level behavior is proven.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Deliberately no service start. See class contract above.
    }
}
