package com.stackbleedctrl.pollen.ai

import java.io.File

data class LocalModelDescriptor(
    val id: String,
    val fileName: String,
    val sizeBytes: Long
)

interface LocalModelInventory {
    fun listAvailableModels(): List<LocalModelDescriptor>
}

/**
 * App-private filesystem inventory only. It does not load, mmap, execute, upload,
 * or otherwise inspect model contents beyond filename and byte size.
 */
class DirectoryLocalModelInventory(
    private val modelDirectory: File
) : LocalModelInventory {
    override fun listAvailableModels(): List<LocalModelDescriptor> =
        modelDirectory
            .listFiles()
            .orEmpty()
            .asSequence()
            .filter { it.isFile }
            .filter { file ->
                val name = file.name.lowercase()
                name.endsWith(".tflite") ||
                    name.endsWith(".onnx") ||
                    name.endsWith(".gguf")
            }
            .map { file ->
                LocalModelDescriptor(
                    id = file.nameWithoutExtension,
                    fileName = file.name,
                    sizeBytes = file.length()
                )
            }
            .sortedBy { it.fileName }
            .toList()
}
