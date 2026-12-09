package com.stackbleedctrl.pollen.fieldrange

import org.junit.Assert.*
import org.junit.Test

class RangeEchoTest {
    private val code = "D4PF72KM"

    @Test fun trialFitsDefaultMtuAndAcceptsTheSameCodeTypedOnAnotherPhone() {
        assertTrue(RangeEcho.isValidCode(RangeEcho.newCode()))
        assertFalse(RangeEcho.isValidCode("O0O0O0O0"))
        val probe = RangeEcho.challenge("d4pf-72km")
        assertEquals(20, probe.size)
        val response = requireNotNull(RangeEcho.reply("D4PF 72KM", probe))
        assertEquals(20, response.size)
        assertTrue(RangeEcho.validReply(code, probe, response))
    }

    @Test fun independentlyComputedWireVectorMatches() {
        fun decode(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val request = decode("000102030405060708090a0be2cb79abfc6169f2")
        val response = decode("000102030405060708090a0b1cdc2f25906f9fbc")
        assertArrayEquals(response, RangeEcho.reply(code, request))
        assertTrue(RangeEcho.validReply(code, request, response))
    }

    @Test fun reflectedStaleOrWrongSessionTrafficCannotCountAsARoundTrip() {
        val a = RangeEcho.challenge(code)
        val b = RangeEcho.challenge(code)
        val response = requireNotNull(RangeEcho.reply(code, a))
        assertFalse(a.contentEquals(b))
        assertFalse(RangeEcho.validReply(code, a, a))
        assertFalse(RangeEcho.validReply(code, b, response))
        assertNull(RangeEcho.reply("D4PF72KN", a))
        assertFalse(RangeEcho.validReply("D4PF72KN", a, response))
        assertFalse(RangeEcho.validReply(code, a, response.copyOf(19)))
        assertNull(RangeEcho.reply(code, a + 0.toByte()))
        for (index in a.indices) {
            val altered = a.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertNull(RangeEcho.reply(code, altered))
            val damaged = response.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertFalse(RangeEcho.validReply(code, a, damaged))
        }
    }
}
