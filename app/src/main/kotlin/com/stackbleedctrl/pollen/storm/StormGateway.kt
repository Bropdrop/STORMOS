package com.stackbleedctrl.pollen.storm

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.security.GeneralSecurityException

/** Blocking, one-shot operations. Call from an explicit Storm Mode action on an IO dispatcher. */
class StormGateway private constructor(private val store: StormStore, private val port: Int) {
    constructor(store: StormStore) : this(store, 8787)

    private val noticeKinds = setOf(StormKind.CENTRE, StormKind.CLOSURE, StormKind.NOTICE)
    private val amendments = setOf(StormKind.CORRECTION, StormKind.WITHDRAWAL)

    /** Only export a record currently authorized by its signer and selected by this operator. */
    fun export(id: String): Boolean {
        check(STORM_TEST_GATEWAY_ENABLED)
        val item = store.outbox().firstOrNull { it.id == id && it.outward }
            ?: throw IllegalArgumentException("Record is ineligible for gateway export")
        val bytes = item.wire.toByteArray(Charsets.US_ASCII)
        val connection = connect("/v1/records")
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", MEDIA)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val created = when (val status = connection.responseCode) {
                201 -> true
                200 -> false
                else -> throw IOException("Drill mailbox returned HTTP $status")
            }
            if (connection.contentType != MEDIA || connection.contentLengthLong != 0L) {
                throw IOException("Unexpected drill mailbox acknowledgement")
            }
            store.markExported(id)
            return created
        } finally {
            connection.disconnect()
        }
    }

    fun importNotices(): Int {
        val items = read("/v1/notices").sortedBy { it.kind in amendments }
        return items.count { item ->
            val notice = when (item.kind) {
                in noticeKinds -> item
                in amendments -> store.outbox().firstOrNull {
                    it.id == item.parent && it.kind in noticeKinds && store.authorizesUpdate(item, it)
                }
                else -> null
            }
            val role = store.contacts().firstOrNull { it.id == notice?.issuer }?.role
            val authorized = role == StormRole.CLOSURE_AUTHORITY ||
                (role == StormRole.CENTRE && notice?.kind == StormKind.CENTRE)
            notice != null && authorized && accept(item)
        }
    }

    fun fetchMailbox(): Int {
        val owner = store.self
        require(FINGERPRINT.matches(owner))
        val active = store.outbox()
        val checkIns = active.filter { it.kind == StormKind.CHECK_IN }.associateBy { it.id }
        var added = read("/v1/mail/$owner").count { item ->
            item.recipient == owner && when (item.kind) {
                StormKind.CHECK_IN -> accept(item)
                StormKind.RECEIPT -> matchesReceipt(item, checkIns[item.parent]) && accept(item)
                else -> false
            }
        }
        // Each lookup discloses only IDs this operator already sent to this endpoint.
        val submitted = store.exportedIds()
        val confirmed = active.filter { it.kind == StormKind.RECEIPT }.mapTo(mutableSetOf()) { it.parent }
        val pending = checkIns.values.filter { it.id in submitted && it.id !in confirmed && it.issuer != owner }
        for (batch in pending.chunked(MAX_RECORDS)) {
            val parents = batch.associateBy { it.id }
            val ids = parents.keys.joinToString(",")
            added += read("/v1/receipts/$ids").count { item ->
                matchesReceipt(item, parents[item.parent]) && accept(item)
            }
        }
        return added
    }

    private fun matchesReceipt(item: StormEnvelope, parent: StormEnvelope?) =
        parent != null && item.kind == StormKind.RECEIPT && item.issuer == parent.recipient &&
            item.recipient == parent.issuer && item.expiresAt == parent.expiresAt

    private fun accept(item: StormEnvelope): Boolean = try {
        store.ingest(item.wire)
    } catch (_: IllegalArgumentException) {
        false // Invalid reference, unknown check-in sender, future timestamp or expired wire.
    } catch (_: GeneralSecurityException) {
        false // The address matched this phone but the ciphertext could not be opened.
    }

    private fun read(path: String): List<StormEnvelope> {
        val connection = connect(path)
        try {
            val status = connection.responseCode
            if (status != 200) throw IOException("Drill mailbox returned HTTP $status")
            if (connection.contentType != MEDIA) throw IOException("Unexpected drill mailbox response")
            if (connection.contentLengthLong > MAX_RESPONSE) throw IOException("Drill response too large")
            val data = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            val start = System.nanoTime()
            connection.inputStream.use { input ->
                while (true) {
                    if (System.nanoTime() - start > 10_000_000_000L) throw IOException("Drill read timed out")
                    val size = input.read(buffer)
                    if (size < 0) break
                    if (data.size() + size > MAX_RESPONSE) throw IOException("Drill response too large")
                    data.write(buffer, 0, size)
                }
            }
            if (data.size() == 0) return emptyList()
            // Bound split and signature verifications even if the mailbox returns malformed data.
            val lines = data.toString("US-ASCII").split('\n', limit = MAX_RECORDS + 1)
            if (lines.size > MAX_RECORDS) throw IOException("Too many drill records")
            return lines.mapNotNull { runCatching { StormCodec.decode(it) }.getOrNull() }.filter { it.outward }
        } finally {
            connection.disconnect()
        }
    }

    private fun connect(path: String): HttpURLConnection {
        check(STORM_TEST_GATEWAY_ENABLED)
        return (URL("http://127.0.0.1:$port$path").openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 3_000
            readTimeout = 3_000
            setRequestProperty("Accept", MEDIA)
            setRequestProperty("Accept-Encoding", "identity")
        }
    }

    companion object {
        /** Host-side interoperability tests use an OS-assigned loopback port. */
        internal fun forLoopbackTest(store: StormStore, port: Int): StormGateway {
            require(port in 1..65535)
            return StormGateway(store, port)
        }

        private const val MEDIA = "application/vnd.pollen.storm-v1"
        private const val MAX_RECORDS = 64
        private const val MAX_RESPONSE = MAX_RECORDS * (16 * 1024 + 1)
        private val FINGERPRINT = Regex("[a-f0-9]{64}")
    }
}
