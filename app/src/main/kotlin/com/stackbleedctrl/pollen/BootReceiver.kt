package com.stackbleedctrl.pollen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.stackbleedctrl.pollen.oslayer.PollenBrainService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        if (!NearbyStartup.fieldEnabled(context) || !NearbyStartup.permissionsGranted(context)) return
        // Foreground app entry will retry if Android restricts this background restoration.
        try {
            ContextCompat.startForegroundService(context, Intent(context, PollenBrainService::class.java))
        } catch (_: IllegalStateException) {
        } catch (_: SecurityException) {
        }
    }
}
