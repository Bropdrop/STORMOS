package com.stackbleedctrl.pollen.ai

enum class LocalModelEligibility {
    ELIGIBLE,
    EMPTY_FILE,
    UNSUPPORTED_FORMAT,
    INVALID_IDENTIFIER
}

object LocalModelSelectionPolicy {
    private val supportedExtensions = setOf("tflite", "onnx", "gguf")

    fun classify(model: LocalModelDescriptor): LocalModelEligibility {
        if (model.id.isBlank() || model.fileName.isBlank()) {
            return LocalModelEligibility.INVALID_IDENTIFIER
        }
        if (model.sizeBytes <= 0L) return LocalModelEligibility.EMPTY_FILE
        val extension = model.fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        if (extension !in supportedExtensions) return LocalModelEligibility.UNSUPPORTED_FORMAT
        return LocalModelEligibility.ELIGIBLE
    }

    fun selectPreferred(models: List<LocalModelDescriptor>): LocalModelDescriptor? =
        models
            .asSequence()
            .filter { classify(it) == LocalModelEligibility.ELIGIBLE }
            .sortedWith(compareBy<LocalModelDescriptor> { it.sizeBytes }.thenBy { it.fileName })
            .firstOrNull()
}
