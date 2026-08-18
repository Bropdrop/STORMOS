package com.stackbleedctrl.pollen.decision.route

import com.stackbleedctrl.pollen.decision.DecisionEvidence
import com.stackbleedctrl.pollen.decision.DecisionFilter
import com.stackbleedctrl.pollen.decision.DecisionPipeline
import com.stackbleedctrl.pollen.decision.DecisionScorer
import com.stackbleedctrl.pollen.decision.EvidenceStatus
import com.stackbleedctrl.pollen.decision.FailureClass
import com.stackbleedctrl.pollen.decision.FilterResult
import com.stackbleedctrl.pollen.decision.ScoreComponent
import kotlin.math.max

object RouteDecisionPipeline {
    const val PEER_FRESH_MS: Long = 10_000L

    val pipeline = DecisionPipeline(
        decisionType = "ROUTE_SELECTION",
        candidateId = { candidate: RouteCandidate -> candidate.peerLabel },
        evidenceProvider = ::hydrate,
        filters = listOf(
            DecisionFilter<RouteCandidate> { candidate, _ ->
                FilterResult(
                    name = "TrustPolicy",
                    passed = candidate.trusted,
                    reason = if (candidate.trusted) "Trusted peer" else "Peer is not trusted"
                )
            },
            DecisionFilter<RouteCandidate> { candidate, _ ->
                FilterResult(
                    name = "LiveChannelPolicy",
                    passed = candidate.liveChannelReady,
                    reason = if (candidate.liveChannelReady) "Live send channel confirmed" else "No live send channel confirmed"
                )
            },
            DecisionFilter<RouteCandidate> { candidate, evidence ->
                val fresh = evidence.first { it.key == "peer_freshness" }.status == EvidenceStatus.PASS
                FilterResult(
                    name = "FreshnessPolicy",
                    passed = fresh,
                    reason = if (fresh) "Peer evidence is fresh" else "Peer evidence is stale or unavailable"
                )
            },
            DecisionFilter<RouteCandidate> { candidate, _ ->
                FilterResult(
                    name = "TransportPolicy",
                    passed = candidate.transportReady,
                    reason = if (candidate.transportReady) "Transport is ready" else "Transport readiness not proven"
                )
            }
        ),
        scorer = DecisionScorer<RouteCandidate> { candidate, evidence ->
            val freshnessAgeMs = evidence
                .first { it.key == "peer_freshness" }
                .value
                .toLongOrNull()
                ?: PEER_FRESH_MS

            val freshnessScore = 1.0 - (freshnessAgeMs.toDouble() / PEER_FRESH_MS.toDouble()).coerceIn(0.0, 1.0)
            val batteryScore = (candidate.batteryPercent ?: 50).coerceIn(0, 100) / 100.0
            val hopPenalty = -0.10 * max(0, candidate.hopCount - 1)

            listOf(
                ScoreComponent("freshness", freshnessScore),
                ScoreComponent("battery", batteryScore),
                ScoreComponent("hop_penalty", hopPenalty)
            )
        }
    )

    private fun hydrate(candidate: RouteCandidate, nowMs: Long): List<DecisionEvidence> {
        val ageMs = candidate.lastSeenAtMs?.let { max(0L, nowMs - it) }
        val freshnessStatus = when {
            ageMs == null -> EvidenceStatus.UNKNOWN
            ageMs <= PEER_FRESH_MS -> EvidenceStatus.PASS
            else -> EvidenceStatus.FAIL
        }

        return listOf(
            DecisionEvidence(
                key = "trust",
                status = if (candidate.trusted) EvidenceStatus.PASS else EvidenceStatus.FAIL,
                value = candidate.trusted.toString(),
                source = "SensitiveTaskPolicy",
                observedAtMs = nowMs,
                failureClass = FailureClass.AUTHORITY_CRITICAL
            ),
            DecisionEvidence(
                key = "live_channel",
                status = if (candidate.liveChannelReady) EvidenceStatus.PASS else EvidenceStatus.FAIL,
                value = candidate.liveChannelReady.toString(),
                source = "Nearby transport state",
                observedAtMs = nowMs,
                failureClass = FailureClass.REQUIRED
            ),
            DecisionEvidence(
                key = "peer_freshness",
                status = freshnessStatus,
                value = ageMs?.toString() ?: "unknown",
                source = "Peer last-seen clock",
                observedAtMs = candidate.lastSeenAtMs ?: nowMs,
                failureClass = FailureClass.REQUIRED
            ),
            DecisionEvidence(
                key = "transport_ready",
                status = if (candidate.transportReady) EvidenceStatus.PASS else EvidenceStatus.FAIL,
                value = candidate.transportReady.toString(),
                source = "TransportCapabilityRegistry",
                observedAtMs = nowMs,
                failureClass = FailureClass.REQUIRED
            )
        )
    }
}
