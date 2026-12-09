package com.stackbleedctrl.pollen.tasks

/** A transport completion and the other operator's reply are separate observations. */
internal class FieldMissionReceipts {
    private data class Message(val sessionId: String, var transferred: Boolean = false, var replied: Boolean = false)
    private val messages = linkedMapOf<String, Message>()

    fun start(id: String, sessionId: String) {
        messages[id] = Message(sessionId)
        if (messages.size > 80) messages.remove(messages.keys.first())
    }

    fun transfer(id: String, successful: Boolean) {
        val message = messages[id] ?: return
        if (successful) message.transferred = true
    }

    fun reply(id: String, sessionId: String): Boolean {
        val message = messages[id] ?: return false
        if (message.sessionId != sessionId || message.replied) return false
        message.replied = true
        return true
    }

    fun confirmed(id: String) = messages[id]?.replied == true
    val latestSentId get() = messages.entries.lastOrNull { it.value.transferred || it.value.replied }?.key.orEmpty()
    val replyCount get() = messages.values.count { it.replied }
    val sentCount get() = messages.values.count { it.transferred || it.replied }
}
