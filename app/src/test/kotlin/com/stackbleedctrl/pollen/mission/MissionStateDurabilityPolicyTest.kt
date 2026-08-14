package com.stackbleedctrl.pollen.mission

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionStateDurabilityPolicyTest {
    @Test
    fun metadataIdentifiersAndTimestampsMayBeCheckpointedWithoutSensitivePayloads() {
        assertTrue(
            MissionStateDurabilityPolicy.mayPersistWithoutEncryptedStore(
                MissionStateDurabilityPolicy.MissionDatum.PENDING_COORDINATE_REQUEST_TASK_ID
            )
        )
        assertTrue(
            MissionStateDurabilityPolicy.mayPersistWithoutEncryptedStore(
                MissionStateDurabilityPolicy.MissionDatum.LATEST_ACK_TARGET_ID
            )
        )
        assertTrue(
            MissionStateDurabilityPolicy.mayPersistWithoutEncryptedStore(
                MissionStateDurabilityPolicy.MissionDatum.LAST_MISSION_EVENT_TIMESTAMP
            )
        )
    }

    @Test
    fun sensitiveMissionMaterialCannotBePersistedWithoutEncryptedStorage() {
        listOf(
            MissionStateDurabilityPolicy.MissionDatum.TRUSTED_PEER_IDENTITY,
            MissionStateDurabilityPolicy.MissionDatum.MISSION_MESSAGE_BODY,
            MissionStateDurabilityPolicy.MissionDatum.COORDINATE_PAYLOAD,
            MissionStateDurabilityPolicy.MissionDatum.NAV_POSITION
        ).forEach { datum ->
            assertFalse(
                "$datum must remain process-local until encrypted-at-rest persistence exists",
                MissionStateDurabilityPolicy.mayPersistWithoutEncryptedStore(datum)
            )
        }
    }
}
