package com.stackbleedctrl.pollen.storm

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.Proxy
import java.net.URL
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** Debug host interoperability drill. Starts the actual Python endpoint and uses the Android HTTP client. */
class StormGatewayDrillTest {
    private class Phone {
        private val keys = StormKeys(
            KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair(),
            KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        )
        private val disk = object : StormStorage {
            private var data: String? = null
            override fun read() = data
            override fun replace(data: String) { this.data = data }
        }
        fun restart() = StormStore(keys, disk)
    }

    @Test fun signedNoticeAndPrivateFamilyRoundTripOverHttp() {
        val script = sequenceOf(File("tools/storm_gateway/server.py"), File("../tools/storm_gateway/server.py"))
            .first { it.isFile }
        val server = ProcessBuilder("python3", "-u", script.absolutePath, "--ephemeral").redirectErrorStream(true).start()
        try {
            val startup = server.inputStream.bufferedReader().readLine().orEmpty()
            assertTrue("Python 3 and cryptography are required. Endpoint startup: $startup", startup.startsWith("Storm drill mailbox listening"))
            val port = startup.substringAfter("127.0.0.1:").substringBefore(".").toInt()
            fun client(store: StormStore) = StormGateway.forLoopbackTest(store, port)
            val sender = Phone().restart()
            val family = Phone().restart()
            val middle = Phone().restart()
            val relayPhone = Phone()
            val gateway = relayPhone.restart()
            sender.pair(family.card, "Family")
            family.pair(sender.card, "Family")

            val checkIn = sender.checkIn(family.self, "Synthetic family check-in", 60, outward = true)
            val localOnly = sender.checkIn(family.self, "Local only", 60)
            val gatewayClient = client(gateway)
            assertTrue(middle.ingest(sender.outbox().single { it.id == checkIn.id }.wire))
            assertTrue(gateway.ingest(middle.outbox().single { it.id == checkIn.id }.wire))
            gateway.ingest(localOnly.wire)
            assertThrows(IllegalArgumentException::class.java) { gatewayClient.export(localOnly.id) }
            assertTrue(gatewayClient.export(checkIn.id))
            assertFalse(gatewayClient.export(checkIn.id))
            assertFalse(checkIn.wire.contains("Synthetic family check-in"))

            val familyClient = client(family)
            assertEquals(1, familyClient.fetchMailbox())
            assertEquals(0, familyClient.fetchMailbox())
            assertEquals("Synthetic family check-in", family.items().single().text)
            assertTrue(sender.items().none { it.status == StormStatus.RECEIVED_BY_CONTACT })
            val privateReceipt = family.confirm(checkIn.id)
            assertThrows(IllegalArgumentException::class.java) { familyClient.export(privateReceipt.id) }
            val receipt = family.confirm(checkIn.id, outward = true)
            assertTrue(familyClient.export(receipt.id))

            val restarted = relayPhone.restart()
            assertEquals(setOf(checkIn.id), restarted.exportedIds())
            assertEquals(0, client(middle).fetchMailbox()) // This relay never exported it.
            assertEquals(1, client(restarted).fetchMailbox()) // Only the receipt returns to C.
            assertEquals(0, client(restarted).fetchMailbox())
            val retained = restarted.outbox().single { it.kind == StormKind.RECEIPT }
            assertEquals(receipt.id, retained.id)
            assertTrue(middle.ingest(retained.wire))
            assertTrue(sender.ingest(middle.outbox().single { it.id == receipt.id }.wire))
            assertEquals(StormStatus.RECEIVED_BY_CONTACT, sender.items().single { it.envelope.id == checkIn.id }.status)

            val beacon = sender.addressBeacon(family.self, "21 Example Street", consent = true)
            family.ingest(beacon.wire)
            val addressReceipt = family.confirm(beacon.id)
            for (item in listOf(beacon, addressReceipt)) {
                gateway.ingest(item.wire)
                assertThrows(IllegalArgumentException::class.java) { gatewayClient.export(item.id) }
            }
            assertEquals(0, client(sender).fetchMailbox())
            assertEquals(0, familyClient.fetchMailbox())
            assertEquals(setOf(checkIn.id), gateway.exportedIds())

            val issuer = Phone().restart()
            val outsider = Phone().restart()
            val centre = Phone().restart()
            gateway.pair(issuer.card, "Drill official", StormRole.CLOSURE_AUTHORITY)
            gateway.pair(centre.card, "Drill centre", StormRole.CENTRE)
            val official = issuer.publish(StormKind.NOTICE, "Drill opening", "Zone A", 60, true)
            val edit = issuer.publish(StormKind.CORRECTION, "Drill delayed", "Zone A", 60, true, official.id)
            val fake = outsider.publish(StormKind.NOTICE, "Unpinned notice", "", 60, true)
            val wrongRole = centre.publish(StormKind.CLOSURE, "Outside scope", "", 60, true)
            val validCentre = centre.publish(StormKind.CENTRE, "Centre hours", "", 60, true)
            outsider.ingest(official.wire)
            val unauthorizedWithdrawal = outsider.publish(StormKind.WITHDRAWAL, "", "", 60, true, official.id)
            issuer.ingest(validCentre.wire)
            val moderatorEdit = issuer.publish(StormKind.CORRECTION, "Updated hours", "", 60, true, validCentre.id)
            val report = sender.publish(StormKind.REQUEST, "Need drill supplies", "", 60, true)
            listOf(issuer to official, issuer to edit, outsider to fake, centre to wrongRole,
                centre to validCentre, outsider to unauthorizedWithdrawal, issuer to moderatorEdit, sender to report).forEach { (store, item) ->
                assertTrue(client(store).export(item.id))
            }
            assertEquals(4, gatewayClient.importNotices())
            assertEquals(0, gatewayClient.importNotices())
            val ingested = gateway.outbox().map { it.id }
            assertTrue(official.id in ingested && edit.id in ingested && validCentre.id in ingested && moderatorEdit.id in ingested)
            assertFalse(fake.id in ingested || wrongRole.id in ingested || report.id in ingested || unauthorizedWithdrawal.id in ingested)
            val exported = URL("http://127.0.0.1:$port/v1/reports").openConnection(Proxy.NO_PROXY)
                .getInputStream().bufferedReader().use { it.readLines() }
            assertEquals(listOf(report.wire), exported)
        } finally {
            server.destroyForcibly()
            server.waitFor()
        }
    }
}
