package com.stackbleedctrl.pollen.tasks

data class AlphaTaskState(
    val taskId: String,
    val taskType: String,
    val targetNodeId: String? = null,
    val targetPeerLabel: String? = null,
    val status: TaskStatus,
    val result: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val latencyMs: Long? = null,
    val targetSessionId: String? = null
)

enum class TaskStatus {
    PENDING,
    COMPLETED,
    FAILED
}

/** Check the exact consent request and approved connection before consuming a private result. */
internal fun AlphaTaskState?.acceptsPrivateResult(id: String?, sender: String?, session: String?, now: Long, maxAge: Long): Boolean =
    this != null && status == TaskStatus.PENDING && taskId == id &&
        !sender.isNullOrBlank() && sender == targetPeerLabel &&
        !session.isNullOrBlank() && session == targetSessionId && now - createdAt in 0L..maxAge
