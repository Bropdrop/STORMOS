package com.stackbleedctrl.pollen.storm

import com.stackbleedctrl.pollen.storm.ui.PeerStage
import com.stackbleedctrl.pollen.storm.ui.StormAction
import com.stackbleedctrl.pollen.storm.ui.StormPeer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** Replace only the Play Services byte link. Each phone has its own identity and disk. */
class StormNearbyLinkTest {
    @get:Rule val directory = TemporaryFolder()

    private class Phone(val name: String, file: File) : StormNearbyLink.Listener {
        private val keys = StormKeys(
            KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair(),
            KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        )
        private val storage = object : StormStorage {
            override fun read() = if (file.exists()) file.readText() else null
            override fun replace(data: String) {
                if (failWrite) throw java.io.IOException("Disk unavailable")
                file.writeText(data)
            }
        }
        var failWrite = false
        var store = StormStore(keys, storage)
        var remote: Phone? = null
        var refuseSave = false
        var checkInEraPeer = false
        var holdAck = false
        var dropPause = false
        var ack: String? = null
        var peers = emptyList<StormPeer>()
        private fun radio() = StormNearbyLink { _, bytes, failed ->
            val other = remote
            if (dropPause && bytes == "STORM1|PAUSE") Unit
            else if (holdAck && bytes.startsWith("STORM1|A|")) ack = bytes
            else if (other == null) failed()
            else other.link.handle(name, bytes)
        }
        var link: StormNearbyLink = radio()

        fun restart() {
            remote = null
            link = radio()
            store = StormStore(keys, storage)
            peers = emptyList()
        }
        fun connect(to: Phone, code: String = "4278") {
            remote = to
            link.attach(this)
            link.initiated(to.name, to.name, code)
            link.connected(to.name)
        }
        fun pass(item: StormEnvelope) {
            store.handoff(item.id).forEach { link.forward(requireNotNull(remote).name, "4278", it.id, it.wire) }
        }
        fun submit(action: StormAction.Post, beforeForward: () -> Unit = {}) = runBlocking {
            submitStormPost(action, { store }) { target, bundle ->
                // Read the file afresh before sending even one radio frame.
                assertTrue(StormStore(keys, storage).outbox().containsAll(bundle))
                beforeForward()
                link.forward(target, bundle) { fail("Transfer submission failed") }
            }
        }
        fun cut() {
            remote?.let { link.disconnected(it.name); it.link.disconnected(name); it.remote = null }
            remote = null
        }
        override fun peersChanged(peers: List<StormPeer>) { this.peers = peers }
        override fun receive(wire: String, saved: (String?) -> Unit) {
            val kindTag = wire.substringAfter('.').substringBefore('.')
            if (refuseSave || (checkInEraPeer && kindTag !in oldKinds)) { saved(null); return }
            store.ingest(wire)
            saved(StormCodec.decode(wire).id)
        }
        override fun relaySaved(id: String, peerName: String) = store.relayAccepted(id, peerName)
        override fun sendFailed() = Unit
        override fun radioFailed() = Unit

        companion object {
            private val oldKinds = setOf("REQUEST", "OFFER", "REPLY", "RESOLVED", "CENTRE", "CLOSURE",
                "NOTICE", "CORRECTION", "WITHDRAWAL", "CHECK_IN", "RECEIPT")
        }
    }

    private fun phone(name: String) = Phone(name, File(directory.root, name))
    private fun connect(a: Phone, b: Phone) {
        a.connect(b)
        b.connect(a)
        a.link.approve(b.name, "4278")
        b.link.approve(a.name, "4278")
        assertEquals(PeerStage.TRUSTED, a.peers.single().stage)
        assertEquals(PeerStage.TRUSTED, b.peers.single().stage)
    }

    @Test fun namedSendAndReplyAreDurableAndAcknowledgeBothHops() {
        val a = phone("Samsung")
        val b = phone("Motorola")
        connect(a, b)
        val post = StormAction.Post(StormKind.REQUEST, "Drinking water", "North", 60, false)
        a.submit(post.copy(body = "Local draft")) { fail("Local save started a handoff") }
        a.failWrite = true
        assertThrows(java.io.IOException::class.java) {
            a.submit(post.copy(target = a.peers.single())) { fail("Failed write started a handoff") }
        }
        a.failWrite = false
        assertTrue(b.store.items().isEmpty())
        a.submit(post.copy(target = a.peers.single()))
        val request = b.store.outbox().single()
        assertEquals(StormStatus.STORED_BY_RELAY, a.store.items().single { it.envelope == request }.status)

        val reply = StormAction.Post(StormKind.REPLY, "Meet at the hall", "", 60, false,
            parent = request.id, target = b.peers.single())
        b.submit(reply)
        val received = a.store.outbox().single { it.kind == StormKind.REPLY }
        assertEquals(request.id, received.parent)
        assertEquals(reply.body, received.body)
        assertEquals(StormStatus.STORED_BY_RELAY, b.store.items().single { it.envelope == received }.status)
        assertEquals(2, b.store.outbox().size)
    }

    @Test fun sessionChangingDuringPostSaveRequiresManualRetryOfTheSameRecord() {
        val a = phone("A")
        val b = phone("B")
        connect(a, b)
        val selected = a.peers.single()
        val post = StormAction.Post(StormKind.OFFER, "Water pickup", "", 60, false, target = selected)
        assertThrows(IllegalArgumentException::class.java) {
            a.submit(post) {
                a.cut()
                connect(a, b) // Same endpoint, name and code as before.
            }
        }
        assertNotEquals(selected.sessionId, a.peers.single().sessionId)
        assertTrue(b.store.outbox().isEmpty())
        val saved = a.store.outbox().single()
        a.cut()
        a.restart()
        assertEquals(saved, a.store.outbox().single())
        connect(a, b)
        assertTrue(b.store.outbox().isEmpty())
        a.pass(saved)
        a.pass(saved)
        assertEquals(listOf(saved), b.store.outbox())
        assertEquals(1, a.store.items().single().relayCount)
    }

    @Test fun earlyApprovalAndResidentReattachConvergeOnlyAfterExplicitLocalApproval() {
        val a = phone("A")
        val b = phone("B")
        a.connect(b)
        b.remote = a
        b.link.attach(b)
        b.link.initiated(a.name, a.name, "4278")
        a.link.approve(b.name, "4278") // The other phone's SDK has not yet reported connected.
        assertEquals(PeerStage.WAITING, a.peers.single().stage)
        b.link.connected(a.name)
        assertEquals(PeerStage.COMPARE, b.peers.single().stage)
        b.link.approve(a.name, "4278")
        assertEquals(PeerStage.TRUSTED, a.peers.single().stage)
        assertEquals(PeerStage.TRUSTED, b.peers.single().stage)

        a.link.detach() // Field can keep the physical link open.
        assertEquals(PeerStage.WAITING, b.peers.single().stage)
        a.link.attach(a)
        assertEquals(PeerStage.COMPARE, a.peers.single().stage)
        a.link.approve(b.name, "4278")
        assertEquals(PeerStage.TRUSTED, b.peers.single().stage)
        a.dropPause = true
        a.link.detach()
        a.link.attach(a)
        assertEquals(PeerStage.COMPARE, a.peers.single().stage)
        a.link.approve(b.name, "4278")
        assertEquals(PeerStage.TRUSTED, a.peers.single().stage)
        assertEquals(PeerStage.TRUSTED, b.peers.single().stage)
    }

    @Test fun waterPickupAndCorrectedRoadReachOfflineResidentViaRestartedCarrier() {
        val a = phone("Resident")
        val b = phone("Carrier")
        val c = phone("Hall")
        val request = a.store.publish(StormKind.REQUEST, "Drinking water", "North district", 1440)
        val road = a.store.publish(StormKind.CLOSURE, "Drill road closed", "Test road", 1440)
        // For this exercise the hall phone also holds the independently pinned drill moderator key.
        a.store.pair(c.store.card, "Exercise moderator", StormRole.CLOSURE_AUTHORITY)
        b.store.pair(c.store.card, "Exercise moderator", StormRole.CLOSURE_AUTHORITY)
        connect(a, b)
        a.pass(request)
        a.pass(request)
        a.pass(road)
        assertEquals(2, b.store.items().size)
        a.cut()
        b.restart()
        assertEquals(2, b.store.items().size)
        assertTrue(c.store.outbox().isEmpty())
        connect(b, c)
        assertTrue(c.store.outbox().isEmpty()) // connecting alone sends no resident items
        b.pass(request)
        b.pass(road)
        val reply = c.store.publish(StormKind.REPLY, "Collect at the hall at 14:00", "", 60, parent = request.id)
        c.pass(reply)
        b.cut()
        connect(b, a)
        b.pass(reply)
        assertEquals(reply.body, a.store.items().single { it.envelope.kind == StormKind.REPLY }.text)
        b.cut()

        val correction = c.store.publish(StormKind.CORRECTION, "Drill road reopened", "", 60, parent = road.id)
        connect(c, b)
        c.pass(correction)
        c.cut()
        b.restart()
        connect(b, a)
        b.pass(road)
        b.pass(road)
        val updated = a.store.items().single { it.envelope.id == road.id }
        assertEquals(correction.body, updated.text)
        assertEquals(a.store.self, updated.envelope.issuer)
        assertEquals(road.issuedAt, updated.envelope.issuedAt)
        assertEquals(c.store.self, updated.latestUpdate?.issuer)
        assertEquals(1, a.store.items().count { it.envelope.id == correction.id })
    }

    @Test fun preBeaconPeerCannotAcknowledgeAnUnsupportedTransfer() {
        val sender = phone("Sender")
        val family = phone("Family")
        sender.store.pair(family.store.card, "Family")
        family.store.pair(sender.store.card, "Sender")
        family.checkInEraPeer = true
        val address = sender.store.addressBeacon(family.store.self, "9 Example Street", true)
        connect(sender, family)
        assertTrue(family.store.items().isEmpty())
        sender.pass(address)
        assertTrue(family.store.items().isEmpty())
        assertEquals(StormStatus.SAVED_ON_DEVICE, sender.store.items().single().status)
        val checkIn = sender.store.checkIn(family.store.self, "Okay", 60)
        sender.pass(checkIn)
        assertEquals(1, sender.store.items().single { it.envelope.id == checkIn.id }.relayCount)
        assertEquals(0, sender.store.items().single { it.envelope.id == address.id }.relayCount)
        family.checkInEraPeer = false
        sender.cut()
        connect(sender, family)
        assertEquals(listOf(checkIn), family.store.outbox())
        sender.pass(address)
        assertEquals(StormStatus.STORED_BY_RELAY, sender.store.items().single { it.envelope.id == address.id }.status)
        val receipt = family.store.confirm(address.id)
        family.pass(receipt)
        assertEquals(StormStatus.RECEIVED_BY_CONTACT, sender.store.items().single { it.envelope.id == address.id }.status)
    }

    @Test fun bothApproveAndOnlyCurrentMatchingSaveAckCounts() {
        val a = phone("A")
        val b = phone("B")
        val item = a.store.publish(StormKind.OFFER, "Heat", "", 60)
        a.connect(b)
        b.connect(a)
        assertThrows(IllegalArgumentException::class.java) { a.link.approve("B", "wrong") }
        a.link.approve("B", "4278")
        assertThrows(IllegalArgumentException::class.java) { a.pass(item) }
        b.link.approve("A", "4278")
        assertThrows(IllegalArgumentException::class.java) { a.link.forward("B", "stale", item.id, item.wire) }
        b.refuseSave = true
        a.pass(item)
        assertEquals(0, a.store.items().single().relayCount)
        b.refuseSave = false
        b.holdAck = true
        a.pass(item)
        assertEquals(1, b.store.items().size)
        val oldAck = requireNotNull(b.ack)
        assertTrue(a.link.handle("B", oldAck.substringBeforeLast('|') + "|wrong-item-id"))
        assertEquals(0, a.store.items().single().relayCount)
        a.cut()
        connect(a, b)
        assertTrue(a.link.handle("B", oldAck))
        assertEquals(0, a.store.items().single().relayCount)
        b.holdAck = false
        a.pass(item)
        assertEquals(1, a.store.items().single().relayCount)
        assertEquals(StormStatus.STORED_BY_RELAY, a.store.items().single().status)
        assertEquals(1, b.store.items().size)
        b.link.detach()
        assertTrue(b.link.handle("A", "STORM1|READY"))
        assertTrue(b.link.handle("A", "POLLEN_MSG|existing-field-packet", fieldActive = false))
        assertFalse(b.link.handle("A", "POLLEN_MSG|existing-field-packet", fieldActive = true))
    }
}
