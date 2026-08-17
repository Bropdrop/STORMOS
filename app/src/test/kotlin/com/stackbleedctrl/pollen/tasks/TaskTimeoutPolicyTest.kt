package com.stackbleedctrl.pollen.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskTimeoutPolicyTest {
    @Test
    fun requestCoordinatesGetsHumanConsentWindow() {
        assertTrue(TaskTimeoutPolicy.requiresHumanConsent(AlphaTaskType.REQUEST_COORDINATES))
        assertEquals(60_000L, TaskTimeoutPolicy.timeoutFor(AlphaTaskType.REQUEST_COORDINATES))
    }

    @Test
    fun everyOtherCurrentTaskKeepsDefaultTimeout() {
        AlphaTaskType.entries
            .filterNot { it == AlphaTaskType.REQUEST_COORDINATES }
            .forEach { taskType ->
                assertFalse("$taskType must not silently become a consent task", TaskTimeoutPolicy.requiresHumanConsent(taskType))
                assertEquals("$taskType timeout changed", 8_000L, TaskTimeoutPolicy.timeoutFor(taskType))
            }
    }
}
