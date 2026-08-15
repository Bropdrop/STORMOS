package com.stackbleedctrl.pollen.future

import org.junit.Assert.assertEquals
import org.junit.Test

class ObservationFreshnessPolicyTest {
    @Test
    fun `boundary observation remains fresh`() {
        assertEquals(
            ObservationFreshness.FRESH,
            ObservationFreshnessPolicy.classify(
                observedAtMs = 1_000L,
                nowMs = 1_000L + ObservationFreshnessPolicy.DEFAULT_MAX_AGE_MS
            )
        )
    }

    @Test
    fun `older observation is stale`() {
        assertEquals(
            ObservationFreshness.STALE,
            ObservationFreshnessPolicy.classify(
                observedAtMs = 1_000L,
                nowMs = 1_000L + ObservationFreshnessPolicy.DEFAULT_MAX_AGE_MS + 1L
            )
        )
    }

    @Test
    fun `future observation is clock anomaly`() {
        assertEquals(
            ObservationFreshness.FUTURE_CLOCK_ANOMALY,
            ObservationFreshnessPolicy.classify(observedAtMs = 2_000L, nowMs = 1_000L)
        )
    }
}
