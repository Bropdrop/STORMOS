package com.stackbleedctrl.pollen.oslayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainServiceStartPolicyTest {
    @Test
    fun coldOrRecreatedServiceStartsMesh() {
        assertEquals(
            BrainServiceStartPolicy.StartAction.START_MESH,
            BrainServiceStartPolicy.actionFor(meshStartedInThisServiceInstance = false)
        )
    }

    @Test
    fun repeatedStartOnSameServiceKeepsLiveMesh() {
        assertEquals(
            BrainServiceStartPolicy.StartAction.KEEP_MESH,
            BrainServiceStartPolicy.actionFor(meshStartedInThisServiceInstance = true)
        )
    }

    @Test
    fun nullIntentIsRecognizedAsStickyRestorationSignal() {
        assertTrue(BrainServiceStartPolicy.isStickyRestoration(intentPresent = false))
        assertFalse(BrainServiceStartPolicy.isStickyRestoration(intentPresent = true))
    }
}
