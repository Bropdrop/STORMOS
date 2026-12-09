package com.stackbleedctrl.pollen.storm

import com.stackbleedctrl.pollen.storm.ui.PeerStage
import com.stackbleedctrl.pollen.storm.ui.StormPeer
import java.util.UUID

/**
 * One hop over the existing Nearby connection. All callbacks, including saved(), run on
 * the main thread. A new Nearby connection always needs a new in-person code comparison.
 * The only automatic traffic is the handshake and the response to a successful save.
 */
class StormNearbyLink(private val send: (String, String, () -> Unit) -> Unit) {
    interface Listener {
        fun peersChanged(peers: List<StormPeer>)
        fun receive(wire: String, saved: (String?) -> Unit)
        fun relaySaved(id: String, peerName: String)
        fun radioFailed()
        fun sendFailed()
    }

    private class Session(val name: String, val code: String) {
        val sessionId = UUID.randomUUID().toString()
        var connected = false
        var approved = false
        var remoteReady = false
        var receiving = 0
        val pending = mutableMapOf<String, String>() // transfer nonce -> immutable item ID
    }

    private val sessions = mutableMapOf<String, Session>()
    private var listener: Listener? = null

    fun radioFailure() { listener?.radioFailed() }

    fun attach(listener: Listener) {
        this.listener = listener
        publish()
    }

    fun detach() {
        listener = null
        sessions.replaceAll { id, s ->
            if (s.connected && s.approved) send(id, "${PREFIX}PAUSE") {}
            // In-flight saves and UI actions cannot acknowledge or send on a later approval.
            Session(s.name, s.code).also { it.connected = s.connected }
        }
    }

    fun initiated(id: String, name: String, code: String) {
        val label = name.filterNot { it.isISOControl() || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }
            .take(40).trim().ifEmpty { id }
        sessions[id] = Session(label, code)
        publish()
    }

    fun connected(id: String) {
        sessions[id]?.connected = true
        publish()
    }

    fun disconnected(id: String) {
        val lost = sessions.remove(id)
        publish()
        if (lost != null && lost.pending.isNotEmpty()) listener?.sendFailed()
    }

    fun reset() {
        sessions.clear()
        publish()
    }

    fun approve(id: String, expectedCode: String) {
        val s = requireNotNull(sessions[id])
        require(listener != null && s.connected && s.code.isNotBlank() && expectedCode == s.code)
        s.approved = true
        send(id, "${PREFIX}READY") {
            if (sessions[id] === s) {
                s.approved = false
                publish()
                listener?.sendFailed()
            }
        }
        // An already-approved peer may have seen an earlier READY on this physical
        // connection while the resident screen was detached. Ask once for its current state.
        if (s.approved && !s.remoteReady) send(id, "${PREFIX}READY?") {}
        publish()
    }

    internal fun forward(target: StormPeer, items: List<StormEnvelope>, failed: () -> Unit) {
        val session = requireNotNull(sessions[target.id])
        require(session.sessionId == target.sessionId && target.stage == PeerStage.TRUSTED)
        items.forEach {
            require(it.expiresAt > System.currentTimeMillis())
            forward(target.id, target.code, it.id, it.wire, failed)
        }
    }

    fun forward(peer: String, expectedCode: String, id: String, wire: String,
                failed: () -> Unit = { listener?.sendFailed() }) {
        val s = requireNotNull(sessions[peer])
        require(listener != null && s.connected && s.approved && s.remoteReady && s.code == expectedCode)
        require(wire.length <= MAX_WIRE && wire.isNotEmpty())
        val nonce = UUID.randomUUID().toString()
        // A manual retransmission supersedes an outstanding attempt for this item.
        s.pending.values.removeAll { it == id }
        require(s.pending.size < 64)
        s.pending[nonce] = id
        send(peer, "${PREFIX}D|$nonce|$wire") {
            if (sessions[peer] === s && s.pending.remove(nonce) != null) failed()
        }
    }

    /** Consume all Storm frames before the field-console raw-payload logger. */
    fun handle(peer: String, raw: String, fieldActive: Boolean = true): Boolean {
        if (!raw.startsWith(PREFIX)) return !fieldActive
        val handler = listener ?: return true
        val s = sessions[peer]?.takeIf { it.connected && it.code.isNotBlank() } ?: return true
        if (raw.length > MAX_WIRE + 128) return true
        val frame = raw.removePrefix(PREFIX)
        if (frame == "PAUSE") {
            sessions[peer] = Session(s.name, s.code).also {
                it.connected = s.connected
                it.approved = s.approved
            }
            publish()
            if (s.pending.isNotEmpty()) handler.sendFailed()
            return true
        }
        if (frame == "READY?") {
            if (s.approved) send(peer, "${PREFIX}READY") {}
            return true
        }
        if (frame == "READY") {
            if (!s.remoteReady) {
                s.remoteReady = true
                if (s.approved) send(peer, "${PREFIX}READY") {}
                publish()
            }
            return true
        }
        if (!s.approved || !s.remoteReady) return true
        val fields = frame.split('|', limit = 3)
        if (fields.size != 3 || !noncePattern.matches(fields[1])) return true
        val nonce = fields[1]
        when (fields[0]) {
            "D" -> if (s.receiving < 4) {
                s.receiving++
                handler.receive(fields[2]) { storedId ->
                    s.receiving--
                    if (storedId != null && sessions[peer] === s && listener === handler) {
                        send(peer, "${PREFIX}A|$nonce|$storedId") { /* a retry re-acknowledges a durable copy */ }
                    }
                }
            }
            "A" -> if (s.pending[nonce] == fields[2]) {
                s.pending.remove(nonce)
                handler.relaySaved(fields[2], s.name)
            }
        }
        return true
    }

    private fun publish() {
        listener?.peersChanged(sessions.map { (id, s) ->
            val stage = when {
                !s.connected || s.code.isBlank() -> PeerStage.CONNECTING
                s.approved && s.remoteReady -> PeerStage.TRUSTED
                s.approved -> PeerStage.WAITING
                else -> PeerStage.COMPARE
            }
            StormPeer(id, s.name, stage, s.code, s.sessionId)
        })
    }

    private companion object {
        const val PREFIX = "STORM1|"
        const val MAX_WIRE = 12_000
        val noncePattern = Regex("[0-9a-f-]{36}")
    }
}
