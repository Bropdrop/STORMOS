package com.stackbleedctrl.pollen.spatial

enum class SpatialPreviewSessionState {
    IDLE,
    BLOCKED,
    READY,
    ACTIVE,
    STOPPED
}

data class SpatialPreviewSessionSnapshot(
    val state: SpatialPreviewSessionState,
    val reason: String
)

/**
 * Pure session boundary for a future local camera preview.
 *
 * This state machine does not open a camera. It only proves that a runtime may
 * transition to ACTIVE after the existing hardware/permission/consent gate has
 * already produced PREVIEW_READY. Any loss of readiness immediately fails closed.
 */
class SpatialPreviewSession {
    private var state: SpatialPreviewSessionState = SpatialPreviewSessionState.IDLE

    fun reconcile(readiness: SpatialMeshReadiness): SpatialPreviewSessionSnapshot {
        state = when (readiness) {
            SpatialMeshReadiness.PREVIEW_READY -> when (state) {
                SpatialPreviewSessionState.ACTIVE -> SpatialPreviewSessionState.ACTIVE
                else -> SpatialPreviewSessionState.READY
            }
            else -> SpatialPreviewSessionState.BLOCKED
        }
        return snapshot("readiness=$readiness")
    }

    fun start(): SpatialPreviewSessionSnapshot {
        state = if (state == SpatialPreviewSessionState.READY) {
            SpatialPreviewSessionState.ACTIVE
        } else {
            SpatialPreviewSessionState.BLOCKED
        }
        return snapshot(if (state == SpatialPreviewSessionState.ACTIVE) "preview session active" else "start rejected")
    }

    fun stop(): SpatialPreviewSessionSnapshot {
        state = SpatialPreviewSessionState.STOPPED
        return snapshot("preview session stopped")
    }

    fun current(): SpatialPreviewSessionSnapshot = snapshot("current")

    private fun snapshot(reason: String) = SpatialPreviewSessionSnapshot(state, reason)
}
