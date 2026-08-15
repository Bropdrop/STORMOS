package com.stackbleedctrl.pollen.ai

enum class LocalInferenceRunStatus {
    MODEL_UNAVAILABLE,
    REQUEST_REJECTED,
    ENGINE_NOT_READY,
    RESULT_REJECTED,
    COMPLETED
}

data class LocalInferenceRun(
    val status: LocalInferenceRunStatus,
    val model: LocalModelDescriptor? = null,
    val result: LocalInferenceResult? = null
)

/**
 * Small orchestration seam for a future on-device runtime.
 *
 * Model selection, bounded request validation, engine readiness and result
 * provenance all have to succeed before a run is accepted. There is deliberately
 * no alternate network/cloud path.
 */
class LocalInferenceOrchestrator(
    private val engine: LocalInferenceEngine
) {
    fun run(
        models: List<LocalModelDescriptor>,
        request: LocalInferenceRequest
    ): LocalInferenceRun {
        val model = LocalModelSelectionPolicy.selectPreferred(models)
            ?: return LocalInferenceRun(LocalInferenceRunStatus.MODEL_UNAVAILABLE)

        if (!LocalInferenceContract.requestAllowed(request)) {
            return LocalInferenceRun(LocalInferenceRunStatus.REQUEST_REJECTED, model)
        }

        if (!engine.isReady(model)) {
            return LocalInferenceRun(LocalInferenceRunStatus.ENGINE_NOT_READY, model)
        }

        val result = engine.infer(model, request)
        if (!LocalInferenceContract.resultValid(model, result)) {
            return LocalInferenceRun(LocalInferenceRunStatus.RESULT_REJECTED, model)
        }

        return LocalInferenceRun(LocalInferenceRunStatus.COMPLETED, model, result)
    }
}
