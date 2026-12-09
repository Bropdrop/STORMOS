package com.stackbleedctrl.pollen.fieldrange

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Fixed-size practice traffic for the radio trial. No field or resident packet uses this format. */
internal object RangeEcho {
    private const val alphabet = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val codeLength = 8
    private const val nonceLength = 12
    private const val frameLength = 20 // fits the default ATT MTU, including the write header
    private val random = SecureRandom()

    fun newCode(): String = buildString(codeLength) {
        repeat(codeLength) { append(alphabet[random.nextInt(alphabet.length)]) }
    }

    fun isValidCode(code: String) = normalized(code) != null

    fun challenge(code: String): ByteArray {
        val key = requireNotNull(normalized(code)) { "Invalid range trial code" }
        return frame(key, 1, ByteArray(nonceLength).also(random::nextBytes))
    }

    fun reply(code: String, challenge: ByteArray): ByteArray? {
        val key = normalized(code) ?: return null
        if (challenge.size != frameLength) return null
        val nonce = challenge.copyOf(nonceLength)
        if (!MessageDigest.isEqual(frame(key, 1, nonce), challenge)) return null
        return frame(key, 2, nonce)
    }

    fun validReply(code: String, challenge: ByteArray, response: ByteArray): Boolean {
        if (response.size != frameLength) return false
        val expected = reply(code, challenge) ?: return false
        return MessageDigest.isEqual(expected, response)
    }

    private fun normalized(code: String): String? {
        if (code.length !in codeLength..16) return null
        val clean = code.filterNot { it == ' ' || it == '-' }.uppercase(java.util.Locale.ROOT)
        return clean.takeIf { it.length == codeLength && it.all { ch -> ch in alphabet } }
    }

    private fun frame(code: String, direction: Int, nonce: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(code.toByteArray(Charsets.US_ASCII), "HmacSHA256"))
        mac.update("StormOS-range-echo-v1".toByteArray(Charsets.US_ASCII))
        mac.update(direction.toByte())
        return nonce + mac.doFinal(nonce).copyOf(frameLength - nonceLength)
    }
}
