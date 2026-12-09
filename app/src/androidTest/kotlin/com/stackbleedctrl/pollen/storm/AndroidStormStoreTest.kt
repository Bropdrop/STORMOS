package com.stackbleedctrl.pollen.storm

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidStormStoreTest {
    @Test fun keystoreDeviceOpensAddressedCiphertextAndSignsADurableReceipt() = withPairedDevice { sender, device ->
        val checkIn = sender.checkIn(device.self, "Instrumented check-in", 1)
        assertTrue(device.ingest(checkIn.wire))
        assertEquals("Instrumented check-in", device.items().single { it.envelope.id == checkIn.id }.text)
        val receipt = device.confirm(checkIn.id)
        assertTrue(sender.ingest(receipt.wire))
        assertEquals(StormStatus.RECEIVED_BY_CONTACT, sender.items().single { it.envelope.id == checkIn.id }.status)
    }

    @Test fun chosenAndroidDeviceDecryptsAddressAndReturnsReceipt() = withPairedDevice { sender, device ->
        val address = "17 Example Lane, Unit 2, Drill Village"
        val beacon = sender.addressBeacon(device.self, address, consent = true)
        assertEquals(StormKind.ADDRESS_BEACON, beacon.kind)
        assertFalse(beacon.outward)
        assertFalse(beacon.wire.contains(address))
        assertTrue(device.ingest(beacon.wire))
        assertFalse(device.ingest(beacon.wire))
        assertEquals(address, device.items().single { it.envelope.id == beacon.id }.text)

        val receipt = device.confirm(beacon.id)
        assertEquals(StormKind.ADDRESS_RECEIPT, receipt.kind)
        assertEquals(beacon.id, receipt.parent)
        assertEquals(device.self, receipt.issuer)
        assertEquals(sender.self, receipt.recipient)
        assertFalse(receipt.outward)
        assertTrue(sender.ingest(receipt.wire))
        assertEquals(StormStatus.RECEIVED_BY_CONTACT, sender.items().single { it.envelope.id == beacon.id }.status)
    }

    private fun withPairedDevice(test: (StormStore, StormStore) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val device = StormStore.open(context)
        assertEquals(device.self, StormCodec.cardFingerprint(device.card))
        val sign = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        val enc = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val ephemeral = object : StormStorage {
            private var contents: String? = null
            override fun read() = contents
            override fun replace(data: String) { contents = data }
        }
        val sender = StormStore(StormKeys(sign.generateKeyPair(), enc.generateKeyPair()), ephemeral)
        sender.pair(device.card, "Device under test")
        device.pair(sender.card, "Storm instrumentation fixture")
        try {
            test(sender, device)
        } finally {
            device.removeContact(sender.self)
        }
    }
}
