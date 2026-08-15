package com.stackbleedctrl.pollen.ai

enum class LocalAiCapability {
    INFERENCE,
    MEMORY_READ,
    MEMORY_WRITE,
    CLOUD_FALLBACK
}

enum class LocalAiDecision {
    ALLOWED_LOCAL,
    CONSENT_REQUIRED,
    MODEL_UNAVAILABLE,
    BLOCKED_CLOUD_FALLBACK
}

/**
 * Local AI is offline-first. Inference may run only when an on-device model is
 * available. Private memory reads/writes require explicit memory consent. Cloud
 * fallback is blocked by default so local operation cannot silently become data
 * egress.
 */
object LocalAiAuthorityPolicy {
    fun decide(
        capability: LocalAiCapability,
        localModelAvailable: Boolean,
        privateMemoryConsent: Boolean
    ): LocalAiDecision = when (capability) {
        LocalAiCapability.CLOUD_FALLBACK -> LocalAiDecision.BLOCKED_CLOUD_FALLBACK
        LocalAiCapability.INFERENCE -> if (localModelAvailable) {
            LocalAiDecision.ALLOWED_LOCAL
        } else {
            LocalAiDecision.MODEL_UNAVAILABLE
        }
        LocalAiCapability.MEMORY_READ,
        LocalAiCapability.MEMORY_WRITE -> when {
            !localModelAvailable -> LocalAiDecision.MODEL_UNAVAILABLE
            !privateMemoryConsent -> LocalAiDecision.CONSENT_REQUIRED
            else -> LocalAiDecision.ALLOWED_LOCAL
        }
    }
}
