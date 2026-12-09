package com.stackbleedctrl.pollen.storm

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidStormStoreTest {
    @Test fun keystoreDeviceOpensAddressedCiphertextAndSignsADurableReceipt() {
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
            val checkIn = sender.checkIn(device.self, "Instrumented check-in", 1)
            assertTrue(device.ingest(checkIn.wire))
            assertEquals("Instrumented check-in", device.items().single { it.envelope.id == checkIn.id }.text)
            val receipt = device.confirm(checkIn.id)
            assertTrue(sender.ingest(receipt.wire))
            assertEquals(StormStatus.RECEIVED_BY_CONTACT, sender.items().single { it.envelope.id == checkIn.id }.status)
        } finally {
            device.removeContact(sender.self)
        }
    }
}
