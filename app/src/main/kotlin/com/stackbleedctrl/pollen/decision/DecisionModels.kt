package com.stackbleedctrl.pollen.decision

enum class EvidenceStatus {
    PASS,
    FAIL,
    UNKNOWN
}

enum class FailureClass {
    OPTIONAL,
    DEGRADABLE,
    REQUIRED,
    AUTHORITY_CRITICAL
}

data class DecisionEvidence(
    val key: String,
    val status: EvidenceStatus,
    val value: String,
    val source: String,
    val observedAtMs: Long,
    val failureClass: FailureClass
)

data class FilterResult(
    val name: String,
    val passed: Boolean,
    val reason: String
)

data class ScoreComponent(
    val name: String,
    val value: Double
)

data class DecisionTrace(
    val candidateId: String,
    val decisionType: String,
    val evidence: List<DecisionEvidence>,
    val filters: List<FilterResult>,
    val scoreComponents: List<ScoreComponent>,
    val totalScore: Double?,
    val eligible: Boolean,
    val selected: Boolean,
    val shadowMode: Boolean,
    val reason: String
)
