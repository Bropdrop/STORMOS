package com.stackbleedctrl.pollen.seek

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.security.MessageDigest

data class SeekBleContact(
    val anonymousId: String,
    val rssi: Int,
    val seenAtMs: Long = System.currentTimeMillis()
)

class BleSeekScanner(
    private val context: Context,
    private val onContact: (SeekBleContact) -> Unit
) {
    private var scanning: Boolean = false

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { handleResult(it) }
        }
    }

    fun isScanning(): Boolean = scanning

    fun canScan(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasScan = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasScan) return false
        }

        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        return hasFine || hasCoarse
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (scanning) return true
        if (!canScan()) return false

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            ?: return false

        val scanner = manager.adapter?.bluetoothLeScanner ?: return false

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            .build()

        return try {
            scanner.startScan(null, settings, callback)
            scanning = true
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            ?: return

        val scanner = manager.adapter?.bluetoothLeScanner ?: return

        try {
            scanner.stopScan(callback)
        } catch (_: SecurityException) {
            // Ignore; scanner is considered stopped locally.
        } catch (_: Exception) {
            // Ignore; scanner is considered stopped locally.
        } finally {
            scanning = false
        }
    }

    private fun handleResult(result: ScanResult) {
        val address = result.device?.address ?: return
        val anonymousId = anonymize(address)

        onContact(
            SeekBleContact(
                anonymousId = anonymousId,
                rssi = result.rssi,
                seenAtMs = System.currentTimeMillis()
            )
        )
    }

    private fun anonymize(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))

        return digest.joinToString("") { "%02x".format(it) }
            .take(10)
            .uppercase()
    }
}
