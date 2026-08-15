package com.stackbleedctrl.pollen.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalInferenceContractTest {
    private val model = LocalModelDescriptor(
        id = "field-model",
        fileName = "field-model.gguf",
        sizeBytes = 1024L
    )

    @Test
    fun `blank or oversized requests are rejected`() {
        assertFalse(LocalInferenceContract.requestAllowed(LocalInferenceRequest("", 32)))
        assertFalse(
            LocalInferenceContract.requestAllowed(
                LocalInferenceRequest("x".repeat(LocalInferenceContract.MAX_PROMPT_CHARS + 1), 32)
            )
        )
        assertFalse(LocalInferenceContract.requestAllowed(LocalInferenceRequest("ok", 0)))
        assertFalse(
            LocalInferenceContract.requestAllowed(
                LocalInferenceRequest("ok", LocalInferenceContract.MAX_OUTPUT_TOKENS + 1)
            )
        )
    }

    @Test
    fun `bounded local request is allowed`() {
        assertTrue(LocalInferenceContract.requestAllowed(LocalInferenceRequest("mesh status", 128)))
    }

    @Test
    fun `result must be local and bound to selected model`() {
        assertTrue(
            LocalInferenceContract.resultValid(
                model,
                LocalInferenceResult("ok", "field-model.gguf", generatedLocally = true)
            )
        )
        assertFalse(
            LocalInferenceContract.resultValid(
                model,
                LocalInferenceResult("ok", "other.gguf", generatedLocally = true)
            )
        )
        assertFalse(
            LocalInferenceContract.resultValid(
                model,
                LocalInferenceResult("ok", "field-model.gguf", generatedLocally = false)
            )
        )
    }
}
