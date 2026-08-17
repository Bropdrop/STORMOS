package com.stackbleedctrl.pollen.transport

/** Alpha 10.26: truth rules for what the HUD/export may call an active transport. */
object TransportInvariantPolicy {
    fun violations(capabilities: List<TransportCapability>): List<String> {
        val active = capabilities.filter { it.state == TransportState.ACTIVE }
        return buildList {
            if (active.size != 1) add("exactly one transport must be ACTIVE; found ${active.size}")
            if (active.singleOrNull()?.type != TransportType.NEARBY_MESH) {
                add("NEARBY_MESH must remain the sole active default fabric")
            }
            capabilities.filter { it.state == TransportState.PLANNED }.forEach {
                if (it.type == TransportType.NEARBY_MESH) add("NEARBY_MESH cannot be PLANNED")
            }
        }
    }

    fun isTruthful(capabilities: List<TransportCapability>): Boolean = violations(capabilities).isEmpty()
}
