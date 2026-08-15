package com.stackbleedctrl.pollen.decision.route

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteDecisionPipelineTest {
    private val now = 1_000_000L

    @Test
    fun untrustedCandidateFailsClosedBeforeScoring() {
        val trace = evaluate(trusted = false)

        assertFalse(trace.eligible)
        assertFalse(trace.selected)
        assertNull(trace.totalScore)
        assertTrue(trace.filters.first { it.name == "TrustPolicy" }.passed.not())
    }

    @Test
    fun staleCandidateFailsClosedBeforeScoring() {
        val trace = evaluate(lastSeenAtMs = now - RouteDecisionPipeline.PEER_FRESH_MS - 1)

        assertFalse(trace.eligible)
        assertNull(trace.totalScore)
        assertTrue(trace.reason.contains("stale", ignoreCase = true))
    }

    @Test
    fun transportNotReadyFailsClosedBeforeScoring() {
        val trace = evaluate(transportReady = false)

        assertFalse(trace.eligible)
        assertNull(trace.totalScore)
        assertTrue(trace.filters.first { it.name == "TransportPolicy" }.passed.not())
    }

    @Test
    fun eligibleCandidateIsScoredButRemainsShadowOnly() {
        val trace = evaluate()

        assertTrue(trace.eligible)
        assertTrue(trace.selected)
        assertTrue(trace.shadowMode)
        assertNotNull(trace.totalScore)
        assertTrue(trace.reason.contains("no side effect authorized", ignoreCase = true))
    }

    @Test
    fun scoreCannotOverrideHardPolicyFailure() {
        val trace = evaluate(
            trusted = false,
            batteryPercent = 100,
            lastSeenAtMs = now
        )

        assertFalse(trace.eligible)
        assertNull(trace.totalScore)
        assertTrue(trace.scoreComponents.isEmpty())
    }

    private fun evaluate(
        trusted: Boolean = true,
        liveChannelReady: Boolean = true,
        lastSeenAtMs: Long? = now - 250,
        transportReady: Boolean = true,
        batteryPercent: Int? = 80
    ) = RouteDecisionPipeline.pipeline.evaluate(
        candidate = RouteCandidate(
            peerLabel = "peer-A",
            trusted = trusted,
            liveChannelReady = liveChannelReady,
            lastSeenAtMs = lastSeenAtMs,
            transportReady = transportReady,
            batteryPercent = batteryPercent,
            hopCount = 1
        ),
        nowMs = now,
        shadowMode = true
    )
}
