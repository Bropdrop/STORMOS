package com.stackbleedctrl.pollen.decision.route

import com.stackbleedctrl.pollen.PollenUiState
import com.stackbleedctrl.pollen.decision.DecisionTrace

/**
 * Converts the already-proven UI/mesh state into a side-effect-free route candidate.
 *
 * This candidate 10.64 evaluator deliberately remains in shadow mode. It may observe
 * and explain route state, but it must not send packets, mutate trust, or authorize
 * mission effects.
 */
object RouteDecisionShadowEvaluator {
    fun evaluate(state: PollenUiState, nowMs: Long): DecisionTrace {
        val candidate = RouteCandidate(
            peerLabel = state.selectedPeerLabel.ifBlank { "unknown-peer" },
            trusted = state.trustedPeerLabel.isNotBlank() &&
                state.selectedPeerLabel.isNotBlank() &&
                state.trustedPeerLabel == state.selectedPeerLabel,
            liveChannelReady = state.activeSendChannelReady,
            lastSeenAtMs = state.selectedPeerLastSeenMs,
            transportReady = state.taskRouteReady,
            batteryPercent = state.fieldMetricsBatteryCurrentPercent,
            hopCount = 1
        )

        return RouteDecisionPipeline.pipeline.evaluate(
            candidate = candidate,
            nowMs = nowMs,
            shadowMode = true
        )
    }
}
