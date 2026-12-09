package com.stackbleedctrl.pollen.swarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyPeerDiscoveryTest {
    @Test fun establishedPeerSurvivesRepeatedDiscoveryAndAdvertisingLoss() {
        val peer = PeerNode("phone", "test phone", connected = true)
        val peers = mutableMapOf(peer.id to peer)
        assertFalse(peers.recordSighting(peer.id, peer.name))
        peers.loseSighting(peer.id)
        assertEquals(peer, peers[peer.id])
    }

    @Test fun discoverablePhoneCanConnectAgainAfterDisconnection() {
        val peers = mutableMapOf<String, PeerNode>()
        assertTrue(peers.recordSighting("phone", "test phone"))
        assertEquals(PeerNode("phone", "test phone"), peers["phone"])
        peers.loseSighting("phone")
        assertTrue(peers.isEmpty())
        assertTrue(peers.recordSighting("phone", "test phone"))
    }
}
