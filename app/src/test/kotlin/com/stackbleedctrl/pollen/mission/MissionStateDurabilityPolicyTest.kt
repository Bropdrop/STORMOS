package com.stackbleedctrl.pollen.mission

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionStateDurabilityPolicyTest {
    @Test
    fun `only coarse event timestamp may be checkpointed without encrypted storage`() {
        assertTrue(
            MissionStateDurabilityPolicy.mayPersistWithoutEncryptedStore(
                MissionStateDurabilityPolicy.MissionDatum.LAST_MISSION_EVENT_TIMESTAMP
            )
        )
    }

    @Test
    fun `linkable identifiers and sensitive mission material require encrypted storage`() {
        listOf(
            MissionStateDurabilityPolicy.MissionDatum.PENDING_COORDINATE_REQUEST_TASK_ID,
            MissionStateDurabilityPolicy.MissionDatum.LATEST_ACK_TARGET_ID,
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
