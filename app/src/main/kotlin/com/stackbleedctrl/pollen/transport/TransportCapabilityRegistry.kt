package com.stackbleedctrl.pollen.transport

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.aware.WifiAwareManager
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransportCapabilityRegistry @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun refreshAllCapabilities(): List<TransportCapability> {
        val capabilities = listOf(
            nearbyMeshCapability(),
            wifiAwareCapability(),
            wifiDirectCapability(),
            bleSeekCapability(),
            vehiclePoweredCapability(),
            loraMeshtasticCapability()
        )

        check(TransportInvariantPolicy.isTruthful(capabilities)) {
            "Transport capability snapshot violated POLLEN active-fabric invariants: " +
                TransportInvariantPolicy.violations(capabilities).joinToString("; ")
        }

        return capabilities
    }

    private fun nearbyMeshCapability(): TransportCapability {
        return TransportCapability(
            type = TransportType.NEARBY_MESH,
            state = TransportState.ACTIVE,
            label = "Nearby Mesh · active default fabric",
            metadata = mapOf("role" to "default")
        )
    }

    private fun wifiAwareCapability(): TransportCapability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return TransportCapability(
                type = TransportType.WIFI_AWARE,
                state = TransportState.UNSUPPORTED,
                label = "Wi-Fi Aware · requires Android 8.0+"
            )
        }

        val supported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)
        val manager = context.getSystemService(WifiAwareManager::class.java)
        val available = manager?.isAvailable == true

        val state = when {
            !supported -> TransportState.UNSUPPORTED
            !available -> TransportState.DISABLED
            else -> TransportState.SUPPORTED
        }

        return TransportCapability(
            type = TransportType.WIFI_AWARE,
            state = state,
            label = "Wi-Fi Aware · ${state.name.lowercase()}",
            metadata = mapOf(
                "android" to Build.VERSION.SDK_INT.toString(),
                "hardwareFeature" to supported.toString(),
                "availableNow" to available.toString()
            )
        )
    }

    private fun wifiDirectCapability(): TransportCapability {
        val supported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
        val manager = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager

        val state = when {
            !supported -> TransportState.UNSUPPORTED
            manager == null -> TransportState.UNKNOWN
            else -> TransportState.SUPPORTED
        }

        return TransportCapability(
            type = TransportType.WIFI_DIRECT,
            state = state,
            label = "Wi-Fi Direct · ${state.name.lowercase()}",
            metadata = mapOf("hardwareFeature" to supported.toString())
        )
    }

    private fun bleSeekCapability(): TransportCapability {
        val hasBle = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val state = when {
            !hasBle -> TransportState.UNSUPPORTED
            adapter == null -> TransportState.UNKNOWN
            !adapter.isEnabled -> TransportState.DISABLED
            else -> TransportState.SUPPORTED
        }

        return TransportCapability(
            type = TransportType.BLE_SEEK,
            state = state,
            label = "BLE SEEK · ${state.name.lowercase()}",
            metadata = mapOf(
                "hardwareFeature" to hasBle.toString(),
                "adapterEnabled" to (adapter?.isEnabled?.toString() ?: "unknown")
            )
        )
    }

    private fun vehiclePoweredCapability(): TransportCapability {
        return TransportCapability(
            type = TransportType.VEHICLE_POWERED,
            state = TransportState.PLANNED,
            label = "Vehicle powered node · planned readiness layer"
        )
    }

    private fun loraMeshtasticCapability(): TransportCapability {
        return TransportCapability(
            type = TransportType.LORA_MESHTASTIC,
            state = TransportState.PLANNED,
            label = "LoRa / Meshtastic bridge · future external transport"
        )
    }
}
