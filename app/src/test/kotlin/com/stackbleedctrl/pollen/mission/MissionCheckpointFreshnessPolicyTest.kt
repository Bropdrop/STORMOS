package com.stackbleedctrl.pollen.mission

import org.junit.Assert.assertEquals
import org.junit.Test

class MissionCheckpointFreshnessPolicyTest {
    @Test
    fun `missing timestamp is missing evidence`() {
        assertEquals(
            CheckpointFreshness.MISSING,
            MissionCheckpointFreshnessPolicy.classify(null, nowMs = 1_000L)
        )
    }

    @Test
    fun `future timestamp is a clock anomaly not fresh evidence`() {
        assertEquals(
            CheckpointFreshness.FUTURE_CLOCK_ANOMALY,
            MissionCheckpointFreshnessPolicy.classify(eventTimestampMs = 1_001L, nowMs = 1_000L)
        )
    }

    @Test
    fun `metadata at freshness boundary remains fresh`() {
        val now = 1_000_000L
        assertEquals(
            CheckpointFreshness.FRESH_METADATA,
            MissionCheckpointFreshnessPolicy.classify(
                eventTimestampMs = now - MissionCheckpointFreshnessPolicy.MAX_METADATA_AGE_MS,
                nowMs = now
            )
        )
    }

    @Test
    fun `metadata beyond freshness boundary is stale`() {
        val now = 1_000_000L
        assertEquals(
            CheckpointFreshness.STALE_METADATA,
            MissionCheckpointFreshnessPolicy.classify(
                eventTimestampMs = now - MissionCheckpointFreshnessPolicy.MAX_METADATA_AGE_MS - 1L,
                nowMs = now
            )
        )
    }
}
