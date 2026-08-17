package com.stackbleedctrl.pollen.tasks

/**
 * Alpha 10.25: deterministic timeout contract for task lifecycles.
 *
 * Human-consent tasks deliberately receive more time than machine-to-machine tasks.
 * This object contains no Android framework dependencies so the policy can be proven in JVM tests.
 */
object TaskTimeoutPolicy {
    const val DEFAULT_TASK_TIMEOUT_MS: Long = 8_000L
    const val HUMAN_CONSENT_TIMEOUT_MS: Long = 60_000L

    fun timeoutFor(taskType: AlphaTaskType): Long =
        if (requiresHumanConsent(taskType)) HUMAN_CONSENT_TIMEOUT_MS else DEFAULT_TASK_TIMEOUT_MS

    fun requiresHumanConsent(taskType: AlphaTaskType): Boolean =
        taskType == AlphaTaskType.REQUEST_COORDINATES
}
