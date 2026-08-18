package com.stackbleedctrl.pollen.decision

fun interface DecisionFilter<C> {
    fun evaluate(candidate: C, evidence: List<DecisionEvidence>): FilterResult
}

fun interface DecisionScorer<C> {
    fun score(candidate: C, evidence: List<DecisionEvidence>): List<ScoreComponent>
}

class DecisionPipeline<C>(
    private val decisionType: String,
    private val candidateId: (C) -> String,
    private val evidenceProvider: (C, Long) -> List<DecisionEvidence>,
    private val filters: List<DecisionFilter<C>>,
    private val scorer: DecisionScorer<C>
) {
    fun evaluate(
        candidate: C,
        nowMs: Long,
        shadowMode: Boolean = true
    ): DecisionTrace = evaluateAll(
        candidates = listOf(candidate),
        nowMs = nowMs,
        shadowMode = shadowMode
    ).single()

    fun evaluateAll(
        candidates: List<C>,
        nowMs: Long,
        shadowMode: Boolean = true
    ): List<DecisionTrace> {
        val evaluated = candidates.map { candidate ->
            evaluateUnselected(candidate, nowMs, shadowMode)
        }

        val winnerId = evaluated
            .asSequence()
            .filter { it.eligible }
            .sortedWith(
                compareByDescending<DecisionTrace> { it.totalScore ?: Double.NEGATIVE_INFINITY }
                    .thenBy { it.candidateId }
            )
            .firstOrNull()
            ?.candidateId

        return evaluated.map { trace ->
            val selected = winnerId != null && trace.eligible && trace.candidateId == winnerId
            trace.copy(
                selected = selected,
                reason = when {
                    !trace.eligible -> trace.reason
                    selected && shadowMode -> "Best eligible candidate selected by shadow pipeline; no side effect authorized"
                    selected -> "Best eligible candidate selected"
                    else -> "Eligible candidate not selected"
                }
            )
        }
    }

    private fun evaluateUnselected(
        candidate: C,
        nowMs: Long,
        shadowMode: Boolean
    ): DecisionTrace {
        val evidence = evidenceProvider(candidate, nowMs)
        val filterResults = filters.map { it.evaluate(candidate, evidence) }
        val eligible = filterResults.all { it.passed }

        if (!eligible) {
            val firstFailure = filterResults.first { !it.passed }
            return DecisionTrace(
                candidateId = candidateId(candidate),
                decisionType = decisionType,
                evidence = evidence,
                filters = filterResults,
                scoreComponents = emptyList(),
                totalScore = null,
                eligible = false,
                selected = false,
                shadowMode = shadowMode,
                reason = firstFailure.reason
            )
        }

        val scoreComponents = scorer.score(candidate, evidence)
        val total = scoreComponents.sumOf { it.value }

        return DecisionTrace(
            candidateId = candidateId(candidate),
            decisionType = decisionType,
            evidence = evidence,
            filters = filterResults,
            scoreComponents = scoreComponents,
            totalScore = total,
            eligible = true,
            selected = false,
            shadowMode = shadowMode,
            reason = "Eligible candidate awaiting selection"
        )
    }
}
