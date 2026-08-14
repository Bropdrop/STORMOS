package com.stackbleedctrl.pollen.transport

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportInvariantPolicyTest {
    @Test
    fun currentArchitectureAllowsOnlyNearbyMeshAsActiveDefault() {
        val capabilities = listOf(
            TransportCapability(TransportType.NEARBY_MESH, TransportState.ACTIVE, "Nearby"),
            TransportCapability(TransportType.WIFI_AWARE, TransportState.SUPPORTED, "Aware"),
            TransportCapability(TransportType.WIFI_DIRECT, TransportState.SUPPORTED, "Direct"),
            TransportCapability(TransportType.BLE_SEEK, TransportState.SUPPORTED, "BLE"),
            TransportCapability(TransportType.VEHICLE_POWERED, TransportState.PLANNED, "Vehicle"),
            TransportCapability(TransportType.LORA_MESHTASTIC, TransportState.PLANNED, "LoRa")
        )
        assertTrue(TransportInvariantPolicy.isTruthful(capabilities))
    }

    @Test
    fun futureTransportCannotSilentlyPresentAsSecondActiveFabric() {
        val capabilities = listOf(
            TransportCapability(TransportType.NEARBY_MESH, TransportState.ACTIVE, "Nearby"),
            TransportCapability(TransportType.WIFI_AWARE, TransportState.ACTIVE, "Aware")
        )
        assertFalse(TransportInvariantPolicy.isTruthful(capabilities))
    }
}
