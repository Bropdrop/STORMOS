package com.stackbleedctrl.pollen

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** A saved field opt-in permits restoration, after Android grants the radio permissions. */
object NearbyStartup {
    fun permissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT <= 32) add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT in 29..32) add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
        }
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
    }

    fun permissionsGranted(context: Context): Boolean = permissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun fieldEnabled(context: Context): Boolean =
        context.getSharedPreferences("field_nearby", Context.MODE_PRIVATE).getBoolean("enabled", false)

    fun setFieldEnabled(context: Context, enabled: Boolean): Boolean =
        context.getSharedPreferences("field_nearby", Context.MODE_PRIVATE).edit().putBoolean("enabled", enabled).commit()
}
