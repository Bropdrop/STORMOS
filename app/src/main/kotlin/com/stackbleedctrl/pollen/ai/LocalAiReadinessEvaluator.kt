package com.stackbleedctrl.pollen.ai

data class LocalAiReadinessSnapshot(
    val modelCount: Int,
    val eligibleModelCount: Int,
    val inferenceDecision: LocalAiDecision,
    val memoryReadDecision: LocalAiDecision,
    val memoryWriteDecision: LocalAiDecision,
    val cloudFallbackDecision: LocalAiDecision
)

object LocalAiReadinessEvaluator {
    fun evaluate(
        models: List<LocalModelDescriptor>,
        privateMemoryConsent: Boolean
    ): LocalAiReadinessSnapshot {
        val eligibleModelCount = models.count {
            LocalModelSelectionPolicy.classify(it) == LocalModelEligibility.ELIGIBLE
        }
        val available = eligibleModelCount > 0

        return LocalAiReadinessSnapshot(
            modelCount = models.size,
            eligibleModelCount = eligibleModelCount,
            inferenceDecision = LocalAiAuthorityPolicy.decide(
                LocalAiCapability.INFERENCE,
                available,
                privateMemoryConsent
            ),
            memoryReadDecision = LocalAiAuthorityPolicy.decide(
                LocalAiCapability.MEMORY_READ,
                available,
                privateMemoryConsent
            ),
            memoryWriteDecision = LocalAiAuthorityPolicy.decide(
                LocalAiCapability.MEMORY_WRITE,
                available,
                privateMemoryConsent
            ),
            cloudFallbackDecision = LocalAiAuthorityPolicy.decide(
                LocalAiCapability.CLOUD_FALLBACK,
                available,
                privateMemoryConsent
            )
        )
    }
}
