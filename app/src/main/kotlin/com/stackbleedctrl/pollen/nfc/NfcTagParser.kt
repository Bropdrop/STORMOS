package com.stackbleedctrl.pollen.nfc

object NfcTagParser {
    private const val PREFIX = "POLLEN_TAG"

    fun parse(raw: String?): NfcMissionTag? {
        val payload = raw?.trim().orEmpty()
        if (payload.isBlank()) return null
        if (!payload.startsWith(PREFIX, ignoreCase = true)) return null

        val fields = payload
            .split("|")
            .drop(1)
            .mapNotNull { part ->
                val key = part.substringBefore("=", "").trim()
                val value = part.substringAfter("=", "").trim()
                if (key.isBlank() || value.isBlank() || key == part) null else key.lowercase() to value
            }
            .toMap()

        return NfcMissionTag(
            rawPayload = payload,
            type = fields["type"] ?: "UNKNOWN",
            id = fields["id"] ?: "UNKNOWN",
            label = fields["label"] ?: "Unnamed tag",
            mission = fields["mission"] ?: "None"
        )
    }
}
