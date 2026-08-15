package com.stackbleedctrl.pollen.spatial

import org.junit.Assert.assertEquals
import org.junit.Test

class SpatialPreviewSessionTest {
    @Test
    fun `preview cannot start before readiness`() {
        val session = SpatialPreviewSession()

        assertEquals(SpatialPreviewSessionState.BLOCKED, session.start().state)
    }

    @Test
    fun `preview starts only after preview ready`() {
        val session = SpatialPreviewSession()

        assertEquals(
            SpatialPreviewSessionState.READY,
            session.reconcile(SpatialMeshReadiness.PREVIEW_READY).state
        )
        assertEquals(SpatialPreviewSessionState.ACTIVE, session.start().state)
    }

    @Test
    fun `loss of consent or permission blocks an active preview`() {
        val session = SpatialPreviewSession()
        session.reconcile(SpatialMeshReadiness.PREVIEW_READY)
        session.start()

        assertEquals(
            SpatialPreviewSessionState.BLOCKED,
            session.reconcile(SpatialMeshReadiness.CONSENT_REQUIRED).state
        )
    }
}
