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
    fun `timestamp metadata requires live revalidation and cannot recreate operational truth`() {
        val result = MissionRestorePolicy.assess(
            MissionMetadataCheckpoint(lastMissionEventTimestampMs = 42L)
        )

        assertEquals(MissionRestoreDisposition.REQUIRES_LIVE_REVALIDATION, result.disposition)
        assertFalse("consent must never survive as an implied approval", result.mayResumeCoordinateDisclosure)
        assertFalse(result.maySatisfyAck)
        assertFalse(result.mayRestoreNavigation)
    }

    @Test
    fun `stale checkpoint is explicit and remains non operational`() {
        val result = MissionRestorePolicy.assess(
            checkpoint = MissionMetadataCheckpoint(lastMissionEventTimestampMs = 1_000L),
            nowMs = 1_000L + MissionCheckpointFreshnessPolicy.MAX_METADATA_AGE_MS + 1L
        )

        assertEquals(MissionRestoreDisposition.STALE_METADATA_ONLY, result.disposition)
        assertFalse(result.mayResumeCoordinateDisclosure)
        assertFalse(result.maySatisfyAck)
        assertFalse(result.mayRestoreNavigation)
    }

    @Test
    fun `future wall clock anomaly is stale evidence`() {
        val result = MissionRestorePolicy.assess(
            checkpoint = MissionMetadataCheckpoint(lastMissionEventTimestampMs = 2_000L),
            nowMs = 1_000L
        )

        assertEquals(MissionRestoreDisposition.STALE_METADATA_ONLY, result.disposition)
        assertFalse(result.mayResumeCoordinateDisclosure)
        assertFalse(result.maySatisfyAck)
        assertFalse(result.mayRestoreNavigation)
    }
}
