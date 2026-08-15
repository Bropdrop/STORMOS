package com.stackbleedctrl.pollen.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalInferenceOrchestratorTest {
    private val model = LocalModelDescriptor("tiny", "tiny.gguf", 10L)

    @Test
    fun `run stops when no eligible model exists`() {
        val orchestrator = LocalInferenceOrchestrator(fakeEngine())

        val run = orchestrator.run(
            models = listOf(LocalModelDescriptor("empty", "empty.gguf", 0L)),
            request = LocalInferenceRequest("status", 32)
        )

        assertEquals(LocalInferenceRunStatus.MODEL_UNAVAILABLE, run.status)
    }

    @Test
    fun `run rejects invalid request before engine execution`() {
        var inferCalled = false
        val engine = object : LocalInferenceEngine {
            override val engineId = "fake"
            override fun isReady(model: LocalModelDescriptor) = true
            override fun infer(model: LocalModelDescriptor, request: LocalInferenceRequest): LocalInferenceResult {
                inferCalled = true
                return LocalInferenceResult("ok", model.fileName, true)
            }
        }

        val run = LocalInferenceOrchestrator(engine).run(listOf(model), LocalInferenceRequest("", 32))

        assertEquals(LocalInferenceRunStatus.REQUEST_REJECTED, run.status)
        assertEquals(false, inferCalled)
    }

    @Test
    fun `non local result is rejected`() {
        val engine = object : LocalInferenceEngine {
            override val engineId = "fake"
            override fun isReady(model: LocalModelDescriptor) = true
            override fun infer(model: LocalModelDescriptor, request: LocalInferenceRequest) =
                LocalInferenceResult("ok", model.fileName, generatedLocally = false)
        }

        val run = LocalInferenceOrchestrator(engine).run(listOf(model), LocalInferenceRequest("status", 32))

        assertEquals(LocalInferenceRunStatus.RESULT_REJECTED, run.status)
    }

    @Test
    fun `valid local result completes`() {
        val run = LocalInferenceOrchestrator(fakeEngine()).run(
            listOf(model),
            LocalInferenceRequest("status", 32)
        )

        assertEquals(LocalInferenceRunStatus.COMPLETED, run.status)
    }

    private fun fakeEngine() = object : LocalInferenceEngine {
        override val engineId = "fake"
        override fun isReady(model: LocalModelDescriptor) = true
        override fun infer(model: LocalModelDescriptor, request: LocalInferenceRequest) =
            LocalInferenceResult("ok", model.fileName, generatedLocally = true)
    }
}
