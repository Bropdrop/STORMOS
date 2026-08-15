package com.stackbleedctrl.pollen.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAiAuthorityPolicyTest {
    @Test fun `local inference requires local model`() {
        assertEquals(
            LocalAiDecision.MODEL_UNAVAILABLE,
            LocalAiAuthorityPolicy.decide(LocalAiCapability.INFERENCE, false, false)
        )
    }

    @Test fun `private memory requires explicit consent`() {
        assertEquals(
            LocalAiDecision.CONSENT_REQUIRED,
            LocalAiAuthorityPolicy.decide(LocalAiCapability.MEMORY_WRITE, true, false)
        )
    }

    @Test fun `consented private memory remains local`() {
        assertEquals(
            LocalAiDecision.ALLOWED_LOCAL,
            LocalAiAuthorityPolicy.decide(LocalAiCapability.MEMORY_READ, true, true)
        )
    }

    @Test fun `cloud fallback is always blocked by this policy`() {
        assertEquals(
            LocalAiDecision.BLOCKED_CLOUD_FALLBACK,
            LocalAiAuthorityPolicy.decide(LocalAiCapability.CLOUD_FALLBACK, true, true)
        )
    }
}
