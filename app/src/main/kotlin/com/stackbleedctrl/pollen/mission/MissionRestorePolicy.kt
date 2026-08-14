package com.stackbleedctrl.pollen.mission

enum class MissionRestoreDisposition {
    EMPTY,
    STALE_METADATA_ONLY,
    REQUIRES_LIVE_REVALIDATION
}

data class MissionRestoreAssessment(
    val disposition: MissionRestoreDisposition,
    val mayResumeCoordinateDisclosure: Boolean,
    val maySatisfyAck: Boolean,
    val mayRestoreNavigation: Boolean
)

/**
 * Process-death restoration policy.
 *
 * A metadata checkpoint is evidence that work existed before process death; it is
 * never proof that consent, peer trust, route freshness, ACK receipt, or NAV
 * provenance remains valid after recreation. Restoration therefore fails closed.
 */
object MissionRestorePolicy {
    fun assess(
        checkpoint: MissionMetadataCheckpoint,
        nowMs: Long? = null
    ): MissionRestoreAssessment {
        val hasMetadata = checkpoint.pendingCoordinateRequestTaskId != null ||
            checkpoint.latestAckTargetId != null ||
            checkpoint.lastMissionEventTimestampMs != null

        val disposition = when {
            !hasMetadata -> MissionRestoreDisposition.EMPTY
            nowMs != null && MissionCheckpointFreshnessPolicy.classify(
                checkpoint.lastMissionEventTimestampMs,
                nowMs
            ) in setOf(
                CheckpointFreshness.MISSING,
                CheckpointFreshness.STALE_METADATA,
                CheckpointFreshness.FUTURE_CLOCK_ANOMALY
            ) -> MissionRestoreDisposition.STALE_METADATA_ONLY
            else -> MissionRestoreDisposition.REQUIRES_LIVE_REVALIDATION
        }

        return MissionRestoreAssessment(
            disposition = disposition,
            mayResumeCoordinateDisclosure = false,
            maySatisfyAck = false,
            mayRestoreNavigation = false
        )
    }
}
