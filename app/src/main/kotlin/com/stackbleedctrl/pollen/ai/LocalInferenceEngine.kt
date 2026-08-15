package com.stackbleedctrl.pollen.ai

data class LocalInferenceRequest(
    val prompt: String,
    val maxOutputTokens: Int
)

data class LocalInferenceResult(
    val text: String,
    val modelFileName: String,
    val generatedLocally: Boolean
)

interface LocalInferenceEngine {
    val engineId: String
    fun isReady(model: LocalModelDescriptor): Boolean
    fun infer(model: LocalModelDescriptor, request: LocalInferenceRequest): LocalInferenceResult
}

/**
 * Contract guard for future inference runtimes.
 *
 * A runtime is acceptable only when it reports a local result, uses the exact
 * selected model identity, and receives a bounded request. No network/cloud
 * fallback exists in this interface.
 */
object LocalInferenceContract {
    const val MAX_PROMPT_CHARS = 8_192
    const val MAX_OUTPUT_TOKENS = 1_024

    fun requestAllowed(request: LocalInferenceRequest): Boolean =
        request.prompt.isNotBlank() &&
            request.prompt.length <= MAX_PROMPT_CHARS &&
            request.maxOutputTokens in 1..MAX_OUTPUT_TOKENS

    fun resultValid(
        model: LocalModelDescriptor,
        result: LocalInferenceResult
    ): Boolean = result.generatedLocally &&
        result.modelFileName == model.fileName
}
