package com.stackbleedctrl.pollen.security

import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class MissionAuditEntry(
    val index: Int,
    val timestampMs: Long,
    val message: String,
    val previousHash: String,
    val hash: String
)

@Singleton
class MissionAuditLog @Inject constructor() {
    private val entries = mutableListOf<MissionAuditEntry>()

    @Synchronized
    fun record(message: String): MissionAuditEntry {
        val previousHash = entries.lastOrNull()?.hash ?: GENESIS_HASH
        val timestampMs = System.currentTimeMillis()
        val index = entries.size + 1

        val hash = hashEntry(
            index = index,
            timestampMs = timestampMs,
            message = message,
            previousHash = previousHash
        )

        val entry = MissionAuditEntry(
            index = index,
            timestampMs = timestampMs,
            message = message,
            previousHash = previousHash,
            hash = hash
        )

        entries += entry
        return entry
    }

    @Synchronized
    fun headHash(): String {
        return entries.lastOrNull()?.hash ?: GENESIS_HASH
    }

    @Synchronized
    fun entryCount(): Int {
        return entries.size
    }

    @Synchronized
    fun exportRecent(limit: Int = 30): String {
        if (entries.isEmpty()) {
            return "- No audit entries recorded"
        }

        return entries.takeLast(limit).joinToString("\n") { entry ->
            "- #${entry.index} · ${entry.timestampMs} · hash=${entry.hash.take(16)} · prev=${entry.previousHash.take(16)} · ${entry.message}"
        }
    }

    private fun hashEntry(
        index: Int,
        timestampMs: Long,
        message: String,
        previousHash: String
    ): String {
        val source = listOf(
            index.toString(),
            timestampMs.toString(),
            message,
            previousHash
        ).joinToString("|")

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))

        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val GENESIS_HASH = "POLLEN-MISSION-GENESIS"
    }
}
