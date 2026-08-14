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
 * provenance remains valid after recreation. Restoration therefore fails closed
 * and requires the live mesh/session to revalidate operational state.
 */
object MissionRestorePolicy {
    fun assess(checkpoint: MissionMetadataCheckpoint): MissionRestoreAssessment {
        val hasMetadata = checkpoint.pendingCoordinateRequestTaskId != null ||
            checkpoint.latestAckTargetId != null ||
            checkpoint.lastMissionEventTimestampMs != null

        return MissionRestoreAssessment(
            disposition = if (hasMetadata) {
                MissionRestoreDisposition.REQUIRES_LIVE_REVALIDATION
            } else {
                MissionRestoreDisposition.EMPTY
            },
            mayResumeCoordinateDisclosure = false,
            maySatisfyAck = false,
            mayRestoreNavigation = false
        )
    }
}
