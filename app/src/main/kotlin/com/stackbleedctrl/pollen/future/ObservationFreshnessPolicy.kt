package com.stackbleedctrl.pollen.future

enum class ObservationFreshness {
    FRESH,
    STALE,
    FUTURE_CLOCK_ANOMALY,
    INVALID_TIMESTAMP
}

object ObservationFreshnessPolicy {
    const val DEFAULT_MAX_AGE_MS = 15_000L

    fun classify(
        observedAtMs: Long,
        nowMs: Long,
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS
    ): ObservationFreshness {
        if (observedAtMs < 0L || nowMs < 0L || maxAgeMs < 0L) {
            return ObservationFreshness.INVALID_TIMESTAMP
        }
        if (observedAtMs > nowMs) return ObservationFreshness.FUTURE_CLOCK_ANOMALY
        return if (nowMs - observedAtMs <= maxAgeMs) {
            ObservationFreshness.FRESH
        } else {
            ObservationFreshness.STALE
        }
    }
}
