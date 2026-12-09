package com.stackbleedctrl.pollen.storm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import com.stackbleedctrl.pollen.MainActivity
import com.stackbleedctrl.pollen.NearbyStartup
import com.stackbleedctrl.pollen.oslayer.PollenBrainService
import org.junit.Assert.assertEquals
import org.junit.rules.ExternalResource

/** Keep launcher tests independent of a previous test's saved Field preference and foreground service. */
class NearbyStartupFixture : ExternalResource() {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    val context: Context get() = instrumentation.targetContext
    val launcher: Intent get() = Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    private val resident get() = context.getSharedPreferences("storm_options", Context.MODE_PRIVATE)
    private val field get() = context.getSharedPreferences("field_nearby", Context.MODE_PRIVATE)
    private var previousResident: Boolean? = null
    private var previousField: Boolean? = null

    override fun before() {
        previousResident = if (resident.contains("enabled")) resident.getBoolean("enabled", false) else null
        previousField = if (field.contains("enabled")) field.getBoolean("enabled", false) else null
        setEnabled(field, null)
        setEnabled(resident, false)
        stopFieldService()

        // Include optional Field permissions so the tests exercise app UI without a platform dialog.
        val permissions = NearbyStartup.permissions() + listOf(
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION
        ) + if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        for (permission in permissions.distinct()) {
            if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) continue
            val command = "pm grant ${context.packageName} $permission"
            ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
                .bufferedReader().use { it.readText() }
            assertEquals(permission, PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(permission))
        }
    }

    fun enableResident() = setEnabled(resident, true)

    override fun after() {
        stopFieldService()
        setEnabled(resident, previousResident)
        setEnabled(field, previousField)
    }

    private fun stopFieldService() {
        context.stopService(Intent(context, PollenBrainService::class.java))
        instrumentation.waitForIdleSync()
    }

    private fun setEnabled(preferences: SharedPreferences, enabled: Boolean?) {
        val editor = preferences.edit()
        if (enabled == null) editor.remove("enabled") else editor.putBoolean("enabled", enabled)
        check(editor.commit())
    }
}
