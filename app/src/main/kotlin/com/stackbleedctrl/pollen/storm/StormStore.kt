package com.stackbleedctrl.pollen.storm

enum class StormStatus { WITHDRAWN, RESOLVED, RECEIVED_BY_CONTACT, CORRECTED, RECEIVED_ON_DEVICE, STORED_BY_RELAY, SAVED_ON_DEVICE, STORED_LOCALLY, PENDING_MODERATOR }

data class StormContact(val id: String, val label: String, val role: StormRole, val card: String)
data class StormItem(
    val envelope: StormEnvelope, val text: String, val status: StormStatus, val verifiedRole: StormRole,
    val lastUpdatedAt: Long, val source: String, val relayCount: Int, val latestUpdate: StormEnvelope?
)

internal interface StormStorage {
    fun read(): String?
    /** Return only once the entire new state is durable, or throw and preserve the old state. */
    fun replace(data: String)
}

private data class Ledger(
    val records: Map<String, StormEnvelope> = emptyMap(),
    val contacts: Map<String, StormContact> = emptyMap(),
    val relays: Map<String, Set<String>> = emptyMap(),
    val exported: Set<String> = emptySet()
)

private val posts = setOf(StormKind.OFFER, StormKind.REQUEST)
private val notices = setOf(StormKind.CENTRE, StormKind.CLOSURE, StormKind.NOTICE)
private val amendments = setOf(StormKind.CORRECTION, StormKind.WITHDRAWAL)
private val terminals = setOf(StormKind.RESOLVED, StormKind.WITHDRAWAL)

class StormStore internal constructor(
    private val keys: StormKeys, private val storage: StormStorage,
    private val now: () -> Long = System::currentTimeMillis
) {
    companion object
    val self: String get() = keys.id
    val card: String get() = keys.card
    private var state = restore(storage.read())
    private val decrypted = mutableMapOf<String, String>()

    @Synchronized fun contacts(): List<StormContact> = state.contacts.values.sortedBy { it.label }

    /** The operator must compare the signed card fingerprint with an independent source. */
    @Synchronized fun pair(card: String, label: String, role: StormRole = StormRole.NEIGHBOR) {
        val id = StormCodec.cardFingerprint(card)
        require(id != self) { "You cannot pin your own role" }
        val name = label.trim()
        StormEncoding.field(name, 96)
        require(name.isNotEmpty()) { "Enter a contact name" }
        require(state.contacts.size < 256 || id in state.contacts) { "Contact list is full" }
        val contact = StormContact(id, name, role, card)
        persist(state.copy(contacts = state.contacts + (id to contact)))
    }

    @Synchronized fun removeContact(id: String) {
        if (id !in state.contacts) return
        persist(state.copy(contacts = state.contacts - id))
        decrypted.clear()
    }

    @Synchronized fun canCorrect(id: String): Boolean {
        val record = state.records[id] ?: return false
        val time = now()
        return record.kind in notices && record.expiresAt > time && !isClosed(id, time)
    }

    @Synchronized fun markExported(id: String) {
        require(state.records[id]?.outward == true) { "Missing signed export consent" }
        if (id !in state.exported) persist(state.copy(exported = state.exported + id))
    }

    @Synchronized fun exportedIds(): Set<String> = state.exported.filterTo(mutableSetOf()) {
        (state.records[it]?.expiresAt ?: 0L) > now()
    }

    @Synchronized fun publish(kind: StormKind, body: String, area: String, ttlMinutes: Int,
                              outward: Boolean = false, parent: String = ""): StormEnvelope {
        require(kind.receiptKind == null && !kind.isReceipt) { "Use a private message action" }
        val time = now()
        val base = if (parent.isEmpty()) null else requireNotNull(state.records[parent]) { "Original item is missing" }
        require(base == null || (base.expiresAt > time && !isClosed(base.id, time))) { "Original item has closed or expired" }
        val expiry = expiry(time, ttlMinutes)
        val end = when {
            base == null -> expiry
            kind == StormKind.REPLY -> minOf(base.expiresAt, expiry)
            else -> base.expiresAt
        }
        val record = StormCodec.create(keys, kind, time, end, "", parent, outward, area.trim(), body.trim())
        require(base == null || structurallyAllowed(record, base)) { "Invalid update for this item" }
        append(record, time)
        return record
    }

    @Synchronized fun checkIn(recipient: String, body: String, ttlMinutes: Int, outward: Boolean = false): StormEnvelope {
        return checkIns(setOf(recipient), body, ttlMinutes, outward).single()
    }

    @Synchronized fun checkIns(recipients: Set<String>, body: String, ttlMinutes: Int,
                               outward: Boolean = false): List<StormEnvelope> {
        require(recipients.isNotEmpty()) { "Select at least one pre-paired contact" }
        val time = now()
        val end = expiry(time, ttlMinutes)
        val records = recipients.map { id ->
            sealedRecord(StormKind.CHECK_IN, id, body.trim(), time, end, outward)
        }
        appendAll(records, time)
        return records
    }

    /** Save one address for one independently paired contact. Nearby transfer is a separate action. */
    @Synchronized fun addressBeacon(recipient: String, address: String, consent: Boolean): StormEnvelope {
        require(consent) { "Approve sharing this address with this contact" }
        val time = now()
        val record = sealedRecord(StormKind.ADDRESS_BEACON, recipient, address.trim(), time,
            time + StormCodec.ADDRESS_LIFETIME, false)
        append(record, time)
        return record
    }

    private fun sealedRecord(kind: StormKind, recipient: String, body: String, time: Long, end: Long,
                             outward: Boolean): StormEnvelope {
        val contact = requireNotNull(state.contacts[recipient]) { "Pair this contact first" }
        val sealed = StormKeys.encrypt(kind, contact, self, time, end, outward, body)
        return StormCodec.create(keys, kind, time, end, recipient, "", outward, "", sealed)
    }

    @Synchronized fun confirm(id: String, outward: Boolean = false): StormEnvelope {
        val base = requireNotNull(state.records[id]) { "Private message is missing" }
        val receiptKind = requireNotNull(base.kind.receiptKind)
        require(!receiptKind.nearbyOnly || !outward) { "Address receipts stay on nearby phones" }
        val time = now()
        require(base.recipient == self && base.issuer in state.contacts &&
            base.expiresAt > time) { "This private message cannot be confirmed" }
        opened(base) // Prove the intended recipient can actually decrypt before signing.
        val existing = state.records.values.firstOrNull { it.kind == receiptKind && it.parent == id &&
            it.issuer == self && (it.outward || !outward) }
        if (existing != null) return existing
        val record = StormCodec.create(keys, receiptKind, time, base.expiresAt, base.issuer, id, outward, "", "")
        append(record, time)
        return record
    }

    /** Throws on invalid input or failed durable write. Exact content retries return false. */
    @Synchronized fun ingest(wire: String): Boolean {
        val record = StormCodec.decode(wire)
        val time = now()
        require(record.expiresAt > time && record.issuedAt <= time + StormCodec.CLOCK_SKEW) { "Expired or future-dated item" }
        if (state.records.containsKey(record.id)) return false
        val base = state.records[record.parent]
        require(base == null || structurallyAllowed(record, base)) { "Unauthorized reference" }
        if (record.kind.receiptKind != null && record.recipient == self) {
            require(record.issuer in state.contacts) { "Unpaired private message sender" }
            keys.decrypt(record)
        }
        append(record, time)
        return true
    }

    /** A stored relay confirmation is deliberately separate from an end-user's signed receipt. */
    @Synchronized fun relayAccepted(id: String, peer: String) {
        val record = state.records[id] ?: return
        StormEncoding.field(peer, 192)
        require(peer.isNotBlank())
        if (record.expiresAt <= now()) return
        val seen = state.relays[id].orEmpty()
        if (peer in seen || seen.size >= 64) return
        persist(state.copy(relays = state.relays + (id to (seen + peer))))
    }

    @Synchronized fun outbox(): List<StormEnvelope> = visible(now()).sortedWith(
        compareBy<StormEnvelope> { it.parent.isNotEmpty() }.thenBy { it.issuedAt }.thenBy { it.id }
    )

    /** A user-selected handoff includes the original and its current amendment/closure.
     * Unrelated replies and other contacts' check-ins are never swept into the handoff. */
    @Synchronized fun handoff(id: String): List<StormEnvelope> {
        val live = visible(now())
        val selected = requireNotNull(live.firstOrNull { it.id == id }) { "Item is unavailable or expired" }
        val base = if (selected.parent.isEmpty()) selected else requireNotNull(state.records[selected.parent])
        val updates = live.filter { it.parent == base.id && authorized(it, base) }
        return listOfNotNull(base, selected, latestUpdate(updates)).distinctBy { it.id }
    }

    private fun latestUpdate(updates: List<StormEnvelope>): StormEnvelope? =
        updates.filter { it.kind == StormKind.WITHDRAWAL }.ifEmpty {
            updates.filter { it.kind in amendments || it.kind in terminals }
        }.maxWithOrNull(compareBy<StormEnvelope> { it.issuedAt }.thenBy { it.id })

    @Synchronized fun items(): List<StormItem> {
        val time = now()
        val records = visible(time)
        val children = records.filter { r -> state.records[r.parent]?.let { authorized(r, it) } == true }.groupBy { it.parent }
        return records.sortedWith(compareByDescending<StormEnvelope> { it.issuedAt }.thenBy { it.id }).map { r ->
            val updates = children[r.id].orEmpty()
            val correction = updates.filter { it.kind == StormKind.CORRECTION }
                .maxWithOrNull(compareBy<StormEnvelope> { it.issuedAt }.thenBy { it.id })
            val latest = latestUpdate(updates)
            val status = when {
                r.kind in amendments && r.issuer == self && state.records[r.parent]?.issuer != self -> StormStatus.PENDING_MODERATOR
                updates.any { it.kind == StormKind.WITHDRAWAL } -> StormStatus.WITHDRAWN
                updates.any { it.kind == StormKind.RESOLVED } -> StormStatus.RESOLVED
                updates.any { it.kind == r.kind.receiptKind } -> StormStatus.RECEIVED_BY_CONTACT
                correction != null -> StormStatus.CORRECTED
                r.kind.receiptKind != null && r.recipient == self -> StormStatus.RECEIVED_ON_DEVICE
                !state.relays[r.id].isNullOrEmpty() -> StormStatus.STORED_BY_RELAY
                r.issuer == self -> StormStatus.SAVED_ON_DEVICE
                else -> StormStatus.STORED_LOCALLY
            }
            val text = when (r.kind) {
                StormKind.CHECK_IN -> when {
                    r.recipient == self && r.issuer in state.contacts -> opened(r)
                    r.issuer == self -> "Private check-in sent"
                    else -> "Sealed check-in"
                }
                StormKind.ADDRESS_BEACON -> if (r.recipient == self && r.issuer in state.contacts) opened(r) else ""
                StormKind.ADDRESS_RECEIPT -> ""
                StormKind.RECEIPT -> "Recipient signed a delivery receipt"
                else -> correction?.body ?: r.body
            }
            val contact = state.contacts[r.issuer]
            StormItem(r, text, status, contact?.role ?: StormRole.NEIGHBOR,
                latest?.issuedAt ?: r.issuedAt,
                if (r.issuer == self) "This phone" else contact?.label ?: r.issuer.take(12),
                state.relays[r.id].orEmpty().size, latest)
        }
    }

    // Keep expiring addresses out of the store's plaintext check-in cache.
    private fun opened(record: StormEnvelope) = if (record.kind == StormKind.ADDRESS_BEACON) keys.decrypt(record)
        else decrypted.getOrPut(record.id) { keys.decrypt(record) }

    private fun expiry(time: Long, minutes: Int): Long {
        require(minutes in 1..(StormCodec.MAX_LIFETIME / 60_000).toInt()) { "Choose a lifetime between 1 minute and 30 days" }
        return time + minutes * 60_000L
    }

    private fun visible(time: Long) = state.records.values.filter { r ->
        r.expiresAt > time && (r.parent.isEmpty() || state.records[r.parent]?.let { base ->
            base.expiresAt > time && structurallyAllowed(r, base) && (authorized(r, base) || r.issuer == self)
        } == true)
    }

    /** Re-evaluated against this receiver's current local pins every time an update is used. */
    @Synchronized fun authorizesUpdate(update: StormEnvelope, base: StormEnvelope): Boolean =
        structurallyAllowed(update, base) && authorized(update, base)

    private fun authorized(child: StormEnvelope, base: StormEnvelope): Boolean {
        if (child.kind !in amendments || child.issuer == base.issuer) return true
        // A pin applies only to its role. Local authors cannot install a pin for themselves.
        return when (state.contacts[child.issuer]?.role) {
            StormRole.CLOSURE_AUTHORITY -> base.kind in notices
            StormRole.CENTRE -> base.kind == StormKind.CENTRE && state.contacts[base.issuer]?.role != StormRole.CLOSURE_AUTHORITY
            else -> false
        }
    }

    private fun structurallyAllowed(child: StormEnvelope, base: StormEnvelope): Boolean {
        if (base.parent.isNotEmpty() || child.parent != base.id || child.expiresAt > base.expiresAt ||
            child.issuedAt < base.issuedAt - StormCodec.CLOCK_SKEW) return false
        if (child.kind != StormKind.REPLY && child.expiresAt != base.expiresAt) return false
        return when (child.kind) {
            StormKind.REPLY -> base.kind in posts
            StormKind.RESOLVED -> base.kind in posts && child.issuer == base.issuer
            StormKind.CORRECTION, StormKind.WITHDRAWAL -> base.kind in notices
            StormKind.RECEIPT, StormKind.ADDRESS_RECEIPT -> child.kind == base.kind.receiptKind &&
                child.issuer == base.recipient && child.recipient == base.issuer
            else -> false
        }
    }

    private fun isClosed(id: String, time: Long): Boolean {
        val base = state.records[id] ?: return false
        return visible(time).any { it.parent == id && it.kind in terminals && authorized(it, base) }
    }

    private fun append(record: StormEnvelope, time: Long) = appendAll(listOf(record), time)

    private fun appendAll(records: List<StormEnvelope>, time: Long) {
        val live = state.records.filterValues { it.expiresAt > time }.toMutableMap()
        for (record in records) {
            // Revalidate previously unordered children when their base finally arrives.
            if (record.parent.isEmpty()) live.entries.removeAll { it.value.parent == record.id && !structurallyAllowed(it.value, record) }
            check(live.size < 2048 || record.id in live) { "Local storm storage is full" }
            if (record.parent.isNotEmpty() && record.parent !in live) {
                check(live.values.count { it.parent.isNotEmpty() && it.parent !in live } < 128) { "Pending item limit reached" }
            }
            live[record.id] = record
        }
        persist(state.copy(records = live, relays = state.relays.filterKeys { it in live }, exported = state.exported.intersect(live.keys)))
        decrypted.keys.retainAll(live.keys)
    }

    private fun persist(next: Ledger) {
        val data = buildString {
            append("STORM-1\t").append(self).append('\n')
            next.contacts.values.forEach { c ->
                append("C\t").append(c.role.name).append('\t').append(StormEncoding.pack(c.label))
                    .append('\t').append(c.card).append('\n')
            }
            next.records.values.forEach { append("E\t").append(it.wire).append('\n') }
            next.exported.forEach { append("X\t").append(it).append('\n') }
            next.relays.forEach { (id, peers) -> peers.forEach { p ->
                append("A\t").append(id).append('\t').append(StormEncoding.pack(p)).append('\n')
            } }
        }
        storage.replace(data)
        state = next
    }

    private fun restore(data: String?): Ledger {
        if (data == null) return Ledger()
        val lines = data.lineSequence().iterator()
        require(lines.hasNext() && lines.next() == "STORM-1\t$self") { "Storm data belongs to a different identity" }
        val records = mutableMapOf<String, StormEnvelope>()
        val contacts = mutableMapOf<String, StormContact>()
        val relays = mutableMapOf<String, MutableSet<String>>()
        val exported = mutableSetOf<String>()
        val time = now()
        for (line in lines) {
            if (line.isEmpty()) continue
            val p = line.split('\t')
            when (p[0]) {
                "C" -> {
                    require(p.size == 4)
                    val id = StormCodec.cardFingerprint(p[3])
                    require(id != self)
                    contacts[id] = StormContact(id, StormEncoding.unpack(p[2]), StormRole.valueOf(p[1]), p[3])
                }
                "E" -> {
                    require(p.size == 2)
                    val record = StormCodec.decode(p[1])
                    if (record.expiresAt > time) records[record.id] = record
                }
                "X" -> { require(p.size == 2); exported.add(p[1]) }
                "A" -> { require(p.size == 3); relays.getOrPut(p[1]) { mutableSetOf() }.add(StormEncoding.unpack(p[2])) }
                else -> error("Unrecognized storm data")
            }
        }
        return Ledger(records, contacts, relays.filterKeys { it in records }, exported.intersect(records.keys))
    }
}
