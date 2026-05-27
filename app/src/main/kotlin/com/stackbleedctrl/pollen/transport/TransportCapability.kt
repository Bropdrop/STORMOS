package com.stackbleedctrl.pollen.transport

enum class TransportType {
    NEARBY_MESH,
    WIFI_AWARE,
    WIFI_DIRECT,
    BLE_SEEK,
    VEHICLE_POWERED,
    LORA_MESHTASTIC,
    UNKNOWN
}

enum class TransportState {
    ACTIVE,
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN,
    DISABLED,
    THROTTLED,
    PLANNED
}

data class TransportCapability(
    val type: TransportType,
    val state: TransportState,
    val label: String,
    val lastCheckedAt: Long = System.currentTimeMillis(),
    val metadata: Map<String, String> = emptyMap()
)
