package com.stackbleedctrl.pollen.swarm

data class PeerNode(
    val id: String,
    val name: String,
    val connected: Boolean = false,
    val verificationCode: String = "",
    val sessionId: String = ""
)

/** Only the connection lifecycle decides when an established Nearby endpoint disconnects. */
internal fun MutableMap<String, PeerNode>.recordSighting(id: String, name: String): Boolean {
    if (this[id]?.let { it.connected || it.sessionId.isNotEmpty() } == true) return false
    this[id] = PeerNode(id, name)
    return true
}

internal fun MutableMap<String, PeerNode>.loseSighting(id: String) {
    if (this[id]?.let { it.connected || it.sessionId.isNotEmpty() } != true) remove(id)
}

/** Target names come from the connection. Never redirect a private reply to another endpoint. */
internal fun Collection<PeerNode>.fieldPeer(label: String, endpointId: String? = null): PeerNode? {
    if (label.isBlank()) return null
    return singleOrNull { it.connected && it.name == label && it.name != it.id }
        ?.takeIf { endpointId == null || it.id == endpointId }
}

internal fun Collection<PeerNode>.selectedFieldPeer(trustedLabel: String): PeerNode? =
    fieldPeer(trustedLabel) ?: firstOrNull { fieldPeer(it.name)?.id == it.id }

internal fun PeerNode.connectionResult(success: Boolean) =
    if (success) copy(connected = true) else copy(connected = false, verificationCode = "", sessionId = "")
