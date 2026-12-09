package com.stackbleedctrl.pollen.security

import com.stackbleedctrl.pollen.swarm.PeerNode
import javax.inject.Inject
import javax.inject.Singleton

/** The local approval belongs to the Nearby handshake that the operator compared. */
@Singleton
class SensitiveTaskPolicy @Inject constructor() {
    private var approved: PeerNode? = null

    fun approve(peer: PeerNode, expectedLabel: String, expectedCode: String): Boolean {
        if (!peer.connected || peer.sessionId.isBlank() || expectedCode.isBlank() ||
            peer.name != expectedLabel || peer.verificationCode != expectedCode) return false
        approved = peer
        return true
    }

    fun clearTrustedPeerLabel() { approved = null }

    fun isApproved(peer: PeerNode?): Boolean = peer != null && peer.connected && approved == peer

    fun currentTrustedPeerLabel(): String = approved?.name.orEmpty()
}
