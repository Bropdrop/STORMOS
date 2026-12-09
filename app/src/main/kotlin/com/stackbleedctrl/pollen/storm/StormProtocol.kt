package com.stackbleedctrl.pollen.storm

import java.security.KeyFactory
import java.security.KeyPair
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

enum class StormKind {
    REQUEST, OFFER, REPLY, RESOLVED, CENTRE, CLOSURE, NOTICE, CORRECTION, WITHDRAWAL,
    CHECK_IN, RECEIPT, ADDRESS_BEACON, ADDRESS_RECEIPT;

    internal val receiptKind: StormKind? get() = when (this) {
        CHECK_IN -> RECEIPT
        ADDRESS_BEACON -> ADDRESS_RECEIPT
        else -> null
    }
    internal val isReceipt get() = this == RECEIPT || this == ADDRESS_RECEIPT
    internal val nearbyOnly get() = this == ADDRESS_BEACON || this == ADDRESS_RECEIPT
}
enum class StormRole { NEIGHBOR, CENTRE, CLOSURE_AUTHORITY }

data class StormEnvelope internal constructor(
    val kind: StormKind, val id: String, val issuedAt: Long, val expiresAt: Long,
    val issuer: String, val recipient: String, val parent: String, val outward: Boolean,
    val area: String, val body: String, val wire: String
)

internal object StormEncoding {
    private val alphabet = Regex("[A-Za-z0-9_-]*")
    @OptIn(ExperimentalEncodingApi::class)
    fun encode(bytes: ByteArray): String = Base64.UrlSafe.encode(bytes).trimEnd('=')
    @OptIn(ExperimentalEncodingApi::class)
    fun decode(value: String): ByteArray {
        require(alphabet.matches(value) && value.length % 4 != 1) { "Invalid base64url" }
        val bytes = Base64.UrlSafe.decode(value.padEnd((value.length + 3) / 4 * 4, '='))
        require(encode(bytes) == value) { "Noncanonical base64url" }
        return bytes
    }
    fun pack(text: String) = encode(text.toByteArray(Charsets.UTF_8))
    fun unpack(value: String): String {
        val text = decode(value).toString(Charsets.UTF_8)
        require(pack(text) == value) { "Invalid UTF-8" }
        return text
    }
    fun hash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
    fun field(value: String, maxBytes: Int) {
        require(value.toByteArray().size <= maxBytes && value.none { it.isISOControl() || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }) { "Invalid or oversized text" }
    }
}

// DER SubjectPublicKeyInfo for id-ecPublicKey + named curve prime256v1 + uncompressed point.
// Requiring its canonical prefix also works on Android 24/25, which lack EC AlgorithmParameters.
private const val P256_SPKI_PREFIX = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE"

private fun signingKey(encoded: String): PublicKey {
    require(encoded.length == 122 && encoded.startsWith(P256_SPKI_PREFIX)) { "Expected a P-256 signing key" }
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(StormEncoding.decode(encoded))) as ECPublicKey
    require(StormEncoding.encode(key.encoded) == encoded) { "Invalid signing key" }
    return key
}

private fun verify(key: PublicKey, text: String, signature: String) {
    require(signature.length in 12..100 && Signature.getInstance("SHA256withECDSA").run {
        initVerify(key)
        update(text.toByteArray(Charsets.US_ASCII))
        verify(StormEncoding.decode(signature))
    }) { "Invalid signature" }
}

internal class StormKeys(private val signing: KeyPair, private val decryption: KeyPair) {
    val signer = StormEncoding.encode(signing.public.encoded)
    val id = StormEncoding.hash(signing.public.encoded)
    val card by lazy {
        val contents = "SC1.$signer.${StormEncoding.encode(decryption.public.encoded)}"
        "$contents.${sign(contents)}"
    }
    fun sign(text: String): String = StormEncoding.encode(Signature.getInstance("SHA256withECDSA").run {
        initSign(signing.private)
        update(text.toByteArray(Charsets.US_ASCII))
        sign()
    })

    fun decrypt(record: StormEnvelope): String {
        require(record.kind.receiptKind != null && record.recipient == id)
        val parts = cipherParts(record.body, record.kind)
        val contentKey = rsa().apply { init(Cipher.DECRYPT_MODE, decryption.private, oaep) }.doFinal(parts[0])
        require(contentKey.size == 32)
        val clear = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(contentKey, "AES"), GCMParameterSpec(128, parts[1]))
            updateAAD(privateHeader(record.kind, record.issuer, record.recipient, record.issuedAt, record.expiresAt, record.outward))
            doFinal(parts[2])
        }
        return clear.toString(Charsets.UTF_8).also {
            require(it.toByteArray(Charsets.UTF_8).contentEquals(clear)) { "Invalid UTF-8" }
            validatePrivateText(record.kind, it)
        }
    }

    companion object {
        // Android Keystore uses SHA-1 for MGF1 on the supported older Android releases.
        private val oaep = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
        private fun rsa() = Cipher.getInstance("RSA/ECB/OAEPPadding")

        fun readCard(card: String): Pair<String, PublicKey> {
            require(card.length <= 1200)
            val p = card.split('.')
            require(p.size == 4 && p[0] == "SC1")
            val sign = signingKey(p[1])
            verify(sign, card.substringBeforeLast('.'), p[3])
            val enc = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(StormEncoding.decode(p[2]))) as RSAPublicKey
            require(enc.modulus.bitLength() == 2048 && enc.publicExponent == java.math.BigInteger.valueOf(65537) &&
                StormEncoding.encode(enc.encoded) == p[2])
            return StormEncoding.hash(sign.encoded) to enc
        }

        private fun privateHeader(kind: StormKind, sender: String, recipient: String, issued: Long, expires: Long, outward: Boolean): ByteArray =
            listOf("S1", kind.name, sender, recipient, issued, expires, outward).joinToString(".").toByteArray(Charsets.US_ASCII)

        private fun maxPrivateBytes(kind: StormKind) = when (kind) {
            StormKind.ADDRESS_BEACON -> StormCodec.MAX_ADDRESS_BYTES
            StormKind.CHECK_IN -> 1024
            else -> throw IllegalArgumentException("Expected a sealed message")
        }

        private fun validatePrivateText(kind: StormKind, text: String) {
            StormEncoding.field(text, maxPrivateBytes(kind))
            require(text.isNotBlank())
        }

        fun encrypt(kind: StormKind, contact: StormContact, sender: String, issued: Long, expires: Long,
                    outward: Boolean, text: String): String {
            validatePrivateText(kind, text)
            val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
            cipher.updateAAD(privateHeader(kind, sender, contact.id, issued, expires, outward))
            val content = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
            val wrap = rsa().apply { init(Cipher.ENCRYPT_MODE, readCard(contact.card).second, oaep) }.doFinal(key.encoded)
            return listOf(wrap, cipher.iv, content).joinToString(":") { StormEncoding.encode(it) }
        }

        fun cipherParts(body: String, kind: StormKind): List<ByteArray> {
            val p = body.split(':')
            require(p.size == 3)
            return p.map(StormEncoding::decode).also { (key, iv, encrypted) ->
                require(key.size == 256 && iv.size == 12 && encrypted.size in 17..(maxPrivateBytes(kind) + 16))
            }
        }
    }
}

object StormCodec {
    fun cardFingerprint(card: String): String = StormKeys.readCard(card).first
    const val MAX_ADDRESS_BYTES = 256
    const val ADDRESS_LIFETIME = 60 * 60 * 1000L
    const val MAX_LIFETIME = 30L * 24 * 60 * 60 * 1000
    const val CLOCK_SKEW = 5L * 60 * 1000
    private val recordId = Regex("[a-f0-9]{32}")
    private val fingerprint = Regex("[a-f0-9]{64}")

    internal fun create(keys: StormKeys, kind: StormKind, issuedAt: Long, expiresAt: Long,
                        recipient: String, parent: String, outward: Boolean, area: String, body: String): StormEnvelope {
        val fields = listOf(kind.name, issuedAt.toString(), expiresAt.toString(), keys.signer, recipient, parent,
            if (outward) "1" else "0", StormEncoding.pack(area), StormEncoding.pack(body))
        val id = contentId(fields)
        val signed = (listOf("S1", fields.first(), id) + fields.drop(1)).joinToString(".")
        return decode("$signed.${keys.sign(signed)}")
    }

    private fun contentId(fields: List<String>) =
        StormEncoding.hash(fields.joinToString(".").toByteArray(Charsets.US_ASCII)).take(32)

    fun decode(wire: String): StormEnvelope {
        require(wire.length in 1..16384)
        val p = wire.split('.')
        require(p.size == 12 && p[0] == "S1" && recordId.matches(p[2]))
        val kind = StormKind.valueOf(p[1])
        val issued = p[3].toLong()
        val expiry = p[4].toLong()
        require(issued > 0 && issued.toString() == p[3] && expiry.toString() == p[4] &&
            expiry > issued && expiry - issued <= MAX_LIFETIME) { "Invalid lifetime" }
        require(p[2] == contentId(listOf(p[1]) + p.subList(3, 11))) { "Invalid content ID" }
        val privateKind = kind.receiptKind != null || kind.isReceipt
        require(if (privateKind) fingerprint.matches(p[6]) else p[6].isEmpty())
        val child = kind.isReceipt || kind in setOf(StormKind.REPLY, StormKind.RESOLVED, StormKind.CORRECTION, StormKind.WITHDRAWAL)
        require(if (child) recordId.matches(p[7]) else p[7].isEmpty())
        require(p[8] in setOf("0", "1"))
        if (kind.nearbyOnly) require(p[8] == "0") { "This item is for nearby handoff only" }
        if (kind == StormKind.ADDRESS_BEACON) require(expiry - issued == ADDRESS_LIFETIME)
        if (kind == StormKind.ADDRESS_RECEIPT) require(expiry - issued <= ADDRESS_LIFETIME + CLOCK_SKEW)
        val area = StormEncoding.unpack(p[9])
        val body = StormEncoding.unpack(p[10])
        StormEncoding.field(area, 192)
        StormEncoding.field(body, 2048)
        if (privateKind) require(area.isEmpty())
        when (kind) {
            StormKind.CHECK_IN, StormKind.ADDRESS_BEACON -> StormKeys.cipherParts(body, kind)
            StormKind.RECEIPT, StormKind.ADDRESS_RECEIPT -> require(body.isEmpty())
            StormKind.WITHDRAWAL, StormKind.RESOLVED -> Unit
            else -> require(body.isNotBlank()) { "Message is empty" }
        }
        val key = signingKey(p[5])
        verify(key, wire.substringBeforeLast('.'), p[11])
        return StormEnvelope(kind, p[2], issued, expiry, StormEncoding.hash(key.encoded),
            p[6], p[7], p[8] == "1", area, body, wire)
    }
}
