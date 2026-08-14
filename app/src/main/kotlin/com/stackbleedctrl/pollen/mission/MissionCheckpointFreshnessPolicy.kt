package com.stackbleedctrl.pollen.mission

enum class CheckpointFreshness {
    MISSING,
    FUTURE_CLOCK_ANOMALY,
    FRESH_METADATA,
    STALE_METADATA
}

/**
 * Freshness applies only to checkpoint metadata. Even FRESH_METADATA does not
 * restore consent, trust, ACK success, coordinates, or NAV state.
 */
object MissionCheckpointFreshnessPolicy {
    const val MAX_METADATA_AGE_MS = 5 * 60 * 1000L

    fun classify(
        eventTimestampMs: Long?,
        nowMs: Long
    ): CheckpointFreshness {
        if (eventTimestampMs == null) return CheckpointFreshness.MISSING
        if (eventTimestampMs > nowMs) return CheckpointFreshness.FUTURE_CLOCK_ANOMALY

        val ageMs = nowMs - eventTimestampMs
        return if (ageMs <= MAX_METADATA_AGE_MS) {
            CheckpointFreshness.FRESH_METADATA
        } else {
            CheckpointFreshness.STALE_METADATA
        }
    }
}
