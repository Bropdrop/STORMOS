package com.stackbleedctrl.pollen.mission

/**
 * Alpha 10.30: explicit process-death boundary for mission state.
 *
 * POLLEN must not confuse ViewModel/service memory with durable operational truth.
 * This policy classifies which data may be checkpointed as metadata and which data
 * requires an encrypted-at-rest store before persistence is allowed.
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
        MissionDatum.PENDING_COORDINATE_REQUEST_TASK_ID,
        MissionDatum.LATEST_ACK_TARGET_ID,
        MissionDatum.LAST_MISSION_EVENT_TIMESTAMP -> PersistenceClass.METADATA_CHECKPOINT_ALLOWED

        MissionDatum.TRUSTED_PEER_IDENTITY,
        MissionDatum.MISSION_MESSAGE_BODY,
        MissionDatum.COORDINATE_PAYLOAD,
        MissionDatum.NAV_POSITION -> PersistenceClass.ENCRYPTED_STORAGE_REQUIRED
    }

    fun mayPersistWithoutEncryptedStore(datum: MissionDatum): Boolean =
        persistenceClass(datum) == PersistenceClass.METADATA_CHECKPOINT_ALLOWED
}

data class MissionMetadataCheckpoint(
    val pendingCoordinateRequestTaskId: String? = null,
    val latestAckTargetId: String? = null,
    val lastMissionEventTimestampMs: Long? = null
)
