package com.stackbleedctrl.pollen.decision.route

import com.stackbleedctrl.pollen.PollenUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteDecisionShadowEvaluatorTest {
    @Test
    fun trustedLiveRouteProducesEligibleShadowTrace() {
        val now = 50_000L
        val state = PollenUiState(
            trustedPeerLabel = "Moto-G",
            selectedPeerLabel = "Moto-G",
            selectedPeerLastSeenMs = now - 100,
            activeSendChannelReady = true,
            taskRouteReady = true,
            fieldMetricsBatteryCurrentPercent = 72
        )

        val trace = RouteDecisionShadowEvaluator.evaluate(state, now)

        assertTrue(trace.eligible)
        assertTrue(trace.shadowMode)
    }

    @Test
    fun rememberedTrustWithoutLiveChannelFailsClosed() {
        val now = 50_000L
        val state = PollenUiState(
            trustedPeerLabel = "Moto-G",
            selectedPeerLabel = "Moto-G",
            selectedPeerLastSeenMs = now - 100,
            activeSendChannelReady = false,
            taskRouteReady = false
        )

        val trace = RouteDecisionShadowEvaluator.evaluate(state, now)

        assertFalse(trace.eligible)
        assertTrue(trace.filters.first { it.name == "LiveChannelPolicy" }.passed.not())
    }
}
