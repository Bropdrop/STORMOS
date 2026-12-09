package com.stackbleedctrl.pollen.swarm

import com.stackbleedctrl.pollen.security.SensitiveTaskPolicy
import org.junit.Assert.*
import org.junit.Test

class FieldPeerApprovalTest {
    private val samsung = PeerNode("endpoint", "Samsung · beb1", true, "1234", "session")
    private val motorola = PeerNode("motorola", "Motorola · abcd", true, "6789", "other")

    @Test fun approvalMustMatchTheDisplayedCodeAndCurrentConnection() {
        val policy = SensitiveTaskPolicy()
        assertFalse(policy.isApproved(samsung))
        assertFalse(policy.approve(samsung, samsung.name, ""))
        assertFalse(policy.approve(samsung, motorola.name, samsung.verificationCode))
        assertFalse(policy.approve(samsung, samsung.name, "4321"))
        assertTrue(policy.approve(samsung, samsung.name, samsung.verificationCode))
        assertTrue(policy.isApproved(samsung))
        assertFalse(policy.isApproved(samsung.copy(connected = false)))
        assertFalse(policy.isApproved(samsung.copy(sessionId = "reconnected")))
        assertFalse(policy.isApproved(samsung.copy(id = "newEndpoint")))
        policy.clearTrustedPeerLabel()
        assertFalse(policy.isApproved(samsung))
    }

    @Test fun discoveryChangesDuringApprovalPreserveTheHandshake() {
        val pending = samsung.copy(connected = false)
        val peers = mutableMapOf(pending.id to pending)
        assertFalse(peers.recordSighting(pending.id, pending.name))
        peers.loseSighting(pending.id)
        assertEquals(samsung, peers.getValue(pending.id).connectionResult(true))
        peers[pending.id] = pending.connectionResult(false)
        assertTrue(peers.recordSighting(pending.id, pending.name))
        assertEquals("", peers.getValue(pending.id).sessionId)
    }

    @Test fun privateRepliesRequireOneConnectedMatchingEndpoint() {
        val peers = listOf(motorola, samsung)
        assertEquals(samsung, peers.selectedFieldPeer(samsung.name))
        assertEquals(samsung, peers.fieldPeer(samsung.name, samsung.id))
        assertNull(peers.fieldPeer(samsung.name, motorola.id))
        assertNull(listOf(motorola, samsung.copy(connected = false)).fieldPeer(samsung.name))
        assertNull((peers + samsung.copy(id = "duplicate")).fieldPeer(samsung.name))
        assertNull(listOf(samsung.copy(name = samsung.id)).selectedFieldPeer(""))
    }
}
