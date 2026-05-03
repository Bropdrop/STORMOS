package com.stackbleedctrl.pollen.nfc

data class NfcMissionTag(
    val rawPayload: String,
    val type: String = "UNKNOWN",
    val id: String = "UNKNOWN",
    val label: String = "Unnamed tag",
    val mission: String = "None"
) {
    val summary: String
        get() = "$type · $id · $label"

    val exportBlock: String
        get() = """
NFC MISSION TAG
---------------
Type: $type
ID: $id
Label: $label
Mission: $mission
Raw: $rawPayload
""".trim()
}
