package com.stackbleedctrl.pollen.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAiReadinessEvaluatorTest {
    @Test
    fun `no model blocks inference and memory`() {
        val snapshot = LocalAiReadinessEvaluator.evaluate(
            models = emptyList(),
            privateMemoryConsent = true
        )

        assertEquals(0, snapshot.modelCount)
        assertEquals(0, snapshot.eligibleModelCount)
        assertEquals(LocalAiDecision.MODEL_UNAVAILABLE, snapshot.inferenceDecision)
        assertEquals(LocalAiDecision.MODEL_UNAVAILABLE, snapshot.memoryReadDecision)
        assertEquals(LocalAiDecision.BLOCKED_CLOUD_FALLBACK, snapshot.cloudFallbackDecision)
    }

    @Test
    fun `zero byte model does not promote readiness`() {
        val snapshot = LocalAiReadinessEvaluator.evaluate(
            models = listOf(LocalModelDescriptor("empty", "empty.gguf", 0L)),
            privateMemoryConsent = true
        )

        assertEquals(1, snapshot.modelCount)
        assertEquals(0, snapshot.eligibleModelCount)
        assertEquals(LocalAiDecision.MODEL_UNAVAILABLE, snapshot.inferenceDecision)
    }

    @Test
    fun `eligible model allows inference but memory still requires consent`() {
        val model = LocalModelDescriptor("tiny", "tiny.gguf", 10L)
        val snapshot = LocalAiReadinessEvaluator.evaluate(
            models = listOf(model),
            privateMemoryConsent = false
        )

        assertEquals(1, snapshot.eligibleModelCount)
        assertEquals(LocalAiDecision.ALLOWED_LOCAL, snapshot.inferenceDecision)
        assertEquals(LocalAiDecision.CONSENT_REQUIRED, snapshot.memoryReadDecision)
        assertEquals(LocalAiDecision.CONSENT_REQUIRED, snapshot.memoryWriteDecision)
        assertEquals(LocalAiDecision.BLOCKED_CLOUD_FALLBACK, snapshot.cloudFallbackDecision)
    }
}
