package com.stackbleedctrl.pollen.swarm

data class PeerNode(
    val id: String,
    val name: String,
    val connected: Boolean = false
)

/** Only the connection lifecycle decides when an established Nearby endpoint disconnects. */
internal fun MutableMap<String, PeerNode>.recordSighting(id: String, name: String): Boolean {
    if (this[id]?.connected == true) return false
    this[id] = PeerNode(id, name)
    return true
}

internal fun MutableMap<String, PeerNode>.loseSighting(id: String) {
    if (this[id]?.connected != true) remove(id)
}
