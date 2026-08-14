package com.stackbleedctrl.pollen.mission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MissionRestorePolicyTest {
    @Test
    fun `empty checkpoint restores no operational state`() {
        val result = MissionRestorePolicy.assess(MissionMetadataCheckpoint())

        assertEquals(MissionRestoreDisposition.EMPTY, result.disposition)
        assertFalse(result.mayResumeCoordinateDisclosure)
        assertFalse(result.maySatisfyAck)
        assertFalse(result.mayRestoreNavigation)
    }

    @Test
    fun `pending coordinate id after process death requires live revalidation`() {
        val result = MissionRestorePolicy.assess(
            MissionMetadataCheckpoint(pendingCoordinateRequestTaskId = "task-123")
        )

        assertEquals(MissionRestoreDisposition.REQUIRES_LIVE_REVALIDATION, result.disposition)
        assertFalse("consent must never survive as an implied approval", result.mayResumeCoordinateDisclosure)
    }

    @Test
    fun `ack target metadata cannot satisfy an ack after recreation`() {
        val result = MissionRestorePolicy.assess(
            MissionMetadataCheckpoint(latestAckTargetId = "mission-456")
        )

        assertEquals(MissionRestoreDisposition.REQUIRES_LIVE_REVALIDATION, result.disposition)
        assertFalse(result.maySatisfyAck)
    }

    @Test
    fun `timestamp metadata cannot recreate nav provenance`() {
        val result = MissionRestorePolicy.assess(
            MissionMetadataCheckpoint(lastMissionEventTimestampMs = 42L)
        )

        assertEquals(MissionRestoreDisposition.REQUIRES_LIVE_REVALIDATION, result.disposition)
        assertFalse(result.mayRestoreNavigation)
    }

    @Test
    fun `stale checkpoint is explicit and remains non operational`() {
        val result = MissionRestorePolicy.assess(
            checkpoint = MissionMetadataCheckpoint(
                pendingCoordinateRequestTaskId = "task-123",
                lastMissionEventTimestampMs = 1_000L
            ),
            nowMs = 1_000L + MissionCheckpointFreshnessPolicy.MAX_METADATA_AGE_MS + 1L
        )

        assertEquals(MissionRestoreDisposition.STALE_METADATA_ONLY, result.disposition)
        assertFalse(result.mayResumeCoordinateDisclosure)
        assertFalse(result.maySatisfyAck)
        assertFalse(result.mayRestoreNavigation)
    }
}
