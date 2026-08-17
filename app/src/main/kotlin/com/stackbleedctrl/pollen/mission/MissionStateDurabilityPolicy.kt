package com.stackbleedctrl.pollen.mission

/**
 * Explicit process-death boundary for mission state.
 *
 * Mission identifiers can link activity across time just as payloads can expose
 * content. Until POLLEN has an encrypted-at-rest store, only a coarse event
 * timestamp may be checkpointed; task/ACK identifiers and all sensitive mission
 * material remain process-local.
 */
object MissionStateDurabilityPolicy {
    enum class MissionDatum {
        PENDING_COORDINATE_REQUEST_TASK_ID,
        LATEST_ACK_TARGET_ID,
        LAST_MISSION_EVENT_TIMESTAMP,
        TRUSTED_PEER_IDENTITY,
        MISSION_MESSAGE_BODY,
        COORDINATE_PAYLOAD,
        NAV_POSITION
    }

    enum class PersistenceClass {
        METADATA_CHECKPOINT_ALLOWED,
        ENCRYPTED_STORAGE_REQUIRED
    }

    fun persistenceClass(datum: MissionDatum): PersistenceClass = when (datum) {
        MissionDatum.LAST_MISSION_EVENT_TIMESTAMP -> PersistenceClass.METADATA_CHECKPOINT_ALLOWED

        MissionDatum.PENDING_COORDINATE_REQUEST_TASK_ID,
        MissionDatum.LATEST_ACK_TARGET_ID,
        MissionDatum.TRUSTED_PEER_IDENTITY,
        MissionDatum.MISSION_MESSAGE_BODY,
        MissionDatum.COORDINATE_PAYLOAD,
        MissionDatum.NAV_POSITION -> PersistenceClass.ENCRYPTED_STORAGE_REQUIRED
    }

    fun mayPersistWithoutEncryptedStore(datum: MissionDatum): Boolean =
        persistenceClass(datum) == PersistenceClass.METADATA_CHECKPOINT_ALLOWED
}

/**
 * Plaintext-safe checkpoint schema. Linkable mission identifiers are intentionally
 * absent; adding them requires an encrypted store and a separate encrypted model.
 */
data class MissionMetadataCheckpoint(
    val lastMissionEventTimestampMs: Long? = null
)
