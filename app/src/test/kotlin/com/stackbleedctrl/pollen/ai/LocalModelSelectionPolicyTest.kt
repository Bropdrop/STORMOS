package com.stackbleedctrl.pollen.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalModelSelectionPolicyTest {
    @Test
    fun `empty model file is ineligible`() {
        assertEquals(
            LocalModelEligibility.EMPTY_FILE,
            LocalModelSelectionPolicy.classify(
                LocalModelDescriptor("model", "model.gguf", 0L)
            )
        )
    }

    @Test
    fun `unsupported extension is ineligible`() {
        assertEquals(
            LocalModelEligibility.UNSUPPORTED_FORMAT,
            LocalModelSelectionPolicy.classify(
                LocalModelDescriptor("model", "model.bin", 10L)
            )
        )
    }

    @Test
    fun `preferred selection is deterministic among eligible models`() {
        val selected = LocalModelSelectionPolicy.selectPreferred(
            listOf(
                LocalModelDescriptor("large", "large.gguf", 500L),
                LocalModelDescriptor("small-b", "b.onnx", 100L),
                LocalModelDescriptor("small-a", "a.tflite", 100L)
            )
        )

        assertEquals("a.tflite", selected?.fileName)
    }

    @Test
    fun `no eligible model yields no selection`() {
        assertNull(
            LocalModelSelectionPolicy.selectPreferred(
                listOf(LocalModelDescriptor("x", "x.bin", 1L))
            )
        )
    }
}
