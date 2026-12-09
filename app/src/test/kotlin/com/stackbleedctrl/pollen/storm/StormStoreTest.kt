package com.stackbleedctrl.pollen.storm

import java.io.IOException
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Test

class StormStoreTest {
    private var clock = 1_800_000_000_000L
    private class Disk : StormStorage {
        var snapshot: String? = null
        var fail = false
        override fun read() = snapshot
        override fun replace(data: String) {
            if (fail) throw IOException("Write failed")
            snapshot = data
        }
    }
    private class Phone(val keys: StormKeys, val disk: Disk, val clock: () -> Long) {
        var store = StormStore(keys, disk, clock)
        fun restart() { store = StormStore(keys, disk, clock) }
    }
    private fun phone(): Phone {
        val sign = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val enc = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        return Phone(StormKeys(sign, enc), Disk()) { clock }
    }
    private fun StormStore.item(id: String) = items().single { it.envelope.id == id }
    private fun rejects(block: () -> Unit) { assertThrows(Exception::class.java) { block() } }

    @Test fun checkInSurvivesTwoIndependentRelaysAndOnlyThePairedRecipientCanConfirm() {
        val a = phone(); val b = phone(); val c = phone(); val d = phone()
        a.store.pair(d.store.card, "Family")
        d.store.pair(a.store.card, "Parent")
        val sent = a.store.checkIn(d.store.self, "I'm okay at the hall", 120, outward = true)
        assertFalse(sent.body.contains("hall"))
        assertTrue(b.store.ingest(sent.wire))
        a.store.relayAccepted(sent.id, "Phone B")
        assertEquals(StormStatus.STORED_BY_RELAY, a.store.item(sent.id).status)
        rejects { b.store.confirm(sent.id) }
        rejects { b.keys.decrypt(sent) }
        d.store.pair(b.store.card, "Volunteer")
        val readdressed = StormCodec.create(b.keys, StormKind.CHECK_IN, clock, sent.expiresAt,
            sent.recipient, "", false, "", sent.body)
        rejects { d.store.ingest(readdressed.wire) }
        b.restart()
        val persisted = b.store.outbox().single()
        assertEquals(sent, persisted)
        assertFalse(b.store.ingest(sent.wire))
        c.store.ingest(persisted.wire)
        c.store.markExported(sent.id)
        c.restart()
        assertEquals(setOf(sent.id), c.store.exportedIds())
        assertTrue(c.store.item(sent.id).text == "Sealed check-in")
        d.store.ingest(c.store.outbox().single().wire)
        d.restart()
        assertEquals("I'm okay at the hall", d.store.item(sent.id).text)

        val bogus = StormCodec.create(b.keys, StormKind.RECEIPT, clock, sent.expiresAt,
            a.store.self, sent.id, true, "", "")
        rejects { a.store.ingest(bogus.wire) }
        val receipt = d.store.confirm(sent.id, outward = true)
        assertEquals(receipt, d.store.confirm(sent.id))
        c.store.ingest(receipt.wire)
        b.store.ingest(c.store.outbox().single { it.kind == StormKind.RECEIPT }.wire)
        a.store.ingest(b.store.outbox().single { it.kind == StormKind.RECEIPT }.wire)
        a.restart()
        assertEquals(StormStatus.RECEIVED_BY_CONTACT, a.store.item(sent.id).status)
        assertEquals(1, a.store.item(sent.id).relayCount)
        assertEquals(a.store.self, sent.issuer)
        assertEquals(d.store.self, receipt.issuer)
        clock = sent.expiresAt
        assertTrue(listOf(a, b, c, d).all { it.store.outbox().isEmpty() })
        rejects { b.store.ingest(sent.wire) }
    }

    @Test fun atomicallyAddressesSeveralContactsAndRejectsUnpairedRecipientOrSender() {
        val a = phone(); val b = phone(); val c = phone()
        a.store.pair(b.store.card, "B")
        rejects { a.store.checkIns(setOf(b.store.self, c.store.self), "Okay", 30) }
        assertTrue(a.store.outbox().isEmpty())
        a.store.pair(c.store.card, "C")
        a.disk.fail = true
        rejects { a.store.checkIns(setOf(b.store.self, c.store.self), "Okay", 30) }
        a.disk.fail = false
        a.restart()
        assertTrue(a.store.outbox().isEmpty())
        val records = a.store.checkIns(setOf(b.store.self, c.store.self), "Okay", 30)
        assertEquals(2, records.distinctBy { it.id }.size)
        assertTrue(records.none { it.outward })
        rejects { a.store.markExported(records.first().id) }
        rejects { b.store.ingest(records.first { it.recipient == b.store.self }.wire) }
        b.store.pair(a.store.card, "A")
        b.store.ingest(records.first { it.recipient == b.store.self }.wire)
        rejects { b.keys.decrypt(records.first { it.recipient == c.store.self }) }
        assertTrue(a.store.exportedIds().isEmpty())
    }

    @Test fun reorderedPublicReplyResolutionAndExpiryConvergeAfterRestart() {
        val a = phone(); val b = phone(); val c = phone()
        val r = a.store.publish(StormKind.REQUEST, "Power for medical equipment", "North village", 60)
        b.store.ingest(r.wire)
        clock += 1_000
        val reply = b.store.publish(StormKind.REPLY, "Power available", "Village hall", 120, parent = r.id)
        rejects { b.store.publish(StormKind.RESOLVED, "", "", 60, parent = r.id) }
        a.store.ingest(reply.wire)
        val resolved = a.store.publish(StormKind.RESOLVED, "", "", 1, parent = r.id)
        assertEquals(r.expiresAt, resolved.expiresAt)
        c.store.ingest(resolved.wire)
        c.store.ingest(reply.wire)
        c.restart()
        assertTrue(c.store.items().isEmpty())
        c.store.ingest(r.wire)
        assertEquals(StormStatus.RESOLVED, c.store.item(r.id).status)
        assertEquals(listOf(r, resolved), c.store.handoff(r.id))
        assertEquals(listOf(r, reply, resolved), c.store.handoff(reply.id))
        assertEquals(listOf(r, resolved), c.store.handoff(resolved.id))
        rejects { c.store.publish(StormKind.REPLY, "Late reply", "", 20, parent = r.id) }
        assertEquals(r.expiresAt, reply.expiresAt)
        clock = r.expiresAt
        c.restart()
        assertTrue(c.store.items().isEmpty())
    }

    @Test fun scopedModerationReevaluatesIndependentPinsAndKeepsOriginalAndUpdateAttribution() {
        val original = phone(); val moderator = phone(); val audience = phone()
        val road = original.store.publish(StormKind.CLOSURE, "Road closed", "Route 3", 90)
        moderator.store.ingest(road.wire)
        // The separately paired moderator's clock is slightly behind the original issuer.
        clock -= 1000
        val change = moderator.store.publish(StormKind.CORRECTION, "One lane open", "Route 3", 10, parent = road.id)
        val withdrawal = moderator.store.publish(StormKind.WITHDRAWAL, "Reopened", "Route 3", 10, parent = road.id)
        assertEquals("Road closed", moderator.store.item(road.id).text)
        rejects { moderator.store.pair(moderator.store.card, "Official", StormRole.CLOSURE_AUTHORITY) }
        audience.store.ingest(change.wire)
        audience.store.ingest(road.wire)
        audience.store.pair(moderator.store.card, "Hall staff", StormRole.CENTRE)
        assertEquals("Road closed", audience.store.item(road.id).text)
        assertFalse(audience.store.outbox().any { it.id == change.id })
        audience.store.pair(moderator.store.card, "Town operations", StormRole.CLOSURE_AUTHORITY)
        val updated = audience.store.item(road.id)
        assertEquals("One lane open", updated.text)
        assertEquals(StormStatus.CORRECTED, updated.status)
        assertEquals(original.store.self, updated.envelope.issuer)
        assertEquals(moderator.store.self, updated.latestUpdate?.issuer)
        assertEquals(change.issuedAt, updated.lastUpdatedAt)
        audience.store.ingest(withdrawal.wire)
        audience.restart()
        assertEquals(StormStatus.WITHDRAWN, audience.store.item(road.id).status)
        audience.store.removeContact(moderator.store.self)
        assertEquals("Road closed", audience.store.item(road.id).text)
        audience.restart()
        assertEquals(StormStatus.STORED_LOCALLY, audience.store.item(road.id).status)
    }

    @Test fun hallPinCannotWithdrawMunicipalCentreButCanModerateOrdinaryCentre() {
        val author = phone(); val hall = phone(); val reader = phone()
        val notice = author.store.publish(StormKind.CENTRE, "Open", "Library", 60)
        hall.store.ingest(notice.wire)
        val change = hall.store.publish(StormKind.WITHDRAWAL, "Closed", "Library", 60, parent = notice.id)
        reader.store.ingest(notice.wire)
        reader.store.ingest(change.wire)
        reader.store.pair(hall.store.card, "Hall", StormRole.CENTRE)
        assertEquals(StormStatus.WITHDRAWN, reader.store.item(notice.id).status)
        reader.store.pair(author.store.card, "Municipality", StormRole.CLOSURE_AUTHORITY)
        assertEquals(StormStatus.STORED_LOCALLY, reader.store.item(notice.id).status)
        val own = author.store.publish(StormKind.WITHDRAWAL, "Closed", "Library", 60, parent = notice.id)
        reader.store.ingest(own.wire)
        assertEquals(StormStatus.WITHDRAWN, reader.store.item(notice.id).status)
    }

    @Test fun tamperedWireConsentTimeCardAndConcurrentDuplicatesFailClosed() {
        val a = phone(); val b = phone()
        val r = a.store.publish(StormKind.OFFER, "Water", "East", 20)
        val wire = r.wire.split('.').toMutableList()
        wire[8] = "1"
        rejects { b.store.ingest(wire.joinToString(".")) }
        val tampered = a.store.card.split('.').toMutableList().also { it[2] = b.store.card.split('.')[2] }
        rejects { b.store.pair(tampered.joinToString("."), "A") }
        val signature = r.wire.substringBeforeLast('.') + "." + StormEncoding.encode(ByteArray(70))
        rejects { b.store.ingest(signature) }
        clock = r.issuedAt - StormCodec.CLOCK_SKEW - 1
        rejects { b.store.ingest(r.wire) }
        clock = r.issuedAt
        b.disk.fail = true
        rejects { b.store.ingest(r.wire) }
        assertTrue(b.store.items().isEmpty())
        b.disk.fail = false
        val workers = Executors.newFixedThreadPool(8)
        try {
            val results = workers.invokeAll((1..24).map { Callable { b.store.ingest(r.wire) } })
            assertEquals(1, results.count { it.get() })
        } finally { workers.shutdownNow() }
        b.restart()
        assertEquals(r, b.store.outbox().single())
        assertFalse(b.store.ingest(r.wire))
    }
}
