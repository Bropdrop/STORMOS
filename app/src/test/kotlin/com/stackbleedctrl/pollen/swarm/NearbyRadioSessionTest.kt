package com.stackbleedctrl.pollen.swarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyRadioSessionTest {
    private val session = NearbyRadioSession()

    @Test fun repeatedFieldStartPreservesPendingAndEstablishedRoles() {
        val initial = session.acquire(NearbyOwner.FIELD)
        assertEquals(NearbyRole.values().toSet(), initial.map { it.role }.toSet())
        assertTrue(session.acquire(NearbyOwner.FIELD).isEmpty())
        initial.forEach { assertTrue(session.complete(it, null)) }
        assertTrue(session.status.value.ready)
        assertTrue(session.acquire(NearbyOwner.FIELD).isEmpty())
        assertTrue(initial.all(session::isCurrent))
    }

    @Test fun fieldStartRetriesOnlyTheFailedResidentRole() {
        val initial = session.acquire(NearbyOwner.RESIDENT)
        val advertising = initial.single { it.role == NearbyRole.ADVERTISING }
        val discovery = initial.single { it.role == NearbyRole.DISCOVERY }
        session.complete(advertising, null)
        session.complete(discovery, "STATUS_RADIO_ERROR (8007)")
        assertEquals("STATUS_RADIO_ERROR (8007)", session.status.value.failureReason)
        assertFalse(session.status.value.ready)

        val retry = session.acquire(NearbyOwner.FIELD).single()
        assertEquals(NearbyRole.DISCOVERY, retry.role)
        assertTrue(session.isCurrent(advertising))
        assertFalse(session.isCurrent(discovery))
        assertFalse(session.complete(discovery, null))
        assertEquals(NearbyRoleStatus.Starting, session.status.value.discovery)
        assertTrue(session.complete(retry, null))
        assertTrue(session.status.value.ready)
    }

    @Test fun lastReleaseInvalidatesOldSdkCallbacksAcrossAReopen() {
        val initial = session.acquire(NearbyOwner.FIELD)
        assertTrue(session.acquire(NearbyOwner.RESIDENT).isEmpty())
        session.recordSighting()
        session.recordConnectionEvent("Connected")
        assertFalse(session.release(NearbyOwner.FIELD))
        assertEquals(1, session.status.value.sightings)
        assertEquals("Connected", session.status.value.lastConnectionEvent)
        assertTrue(initial.all(session::isCurrent))
        assertFalse(session.release(NearbyOwner.FIELD))
        assertTrue(session.release(NearbyOwner.RESIDENT))
        assertEquals(NearbyRadioStatus(), session.status.value)

        val reopened = session.acquire(NearbyOwner.RESIDENT)
        assertEquals(2, reopened.size)
        initial.forEach { assertFalse(session.complete(it, "stale")) }
        assertTrue(reopened.all(session::isCurrent))
        assertEquals(NearbyRoleStatus.Starting, session.status.value.advertising)
        assertEquals(NearbyRoleStatus.Starting, session.status.value.discovery)
    }

    @Test fun residentReleasePreservesFieldAndCanRejoinPendingSession() {
        val initial = session.acquire(NearbyOwner.RESIDENT)
        session.fieldServiceFailed("Foreground service permission denied")
        assertEquals("Foreground service permission denied", session.status.value.fieldServiceError)
        assertTrue(session.acquire(NearbyOwner.FIELD).isEmpty())
        assertEquals(null, session.status.value.fieldServiceError)
        assertFalse(session.release(NearbyOwner.RESIDENT))
        assertTrue(session.acquire(NearbyOwner.RESIDENT).isEmpty())
        initial.forEach { assertTrue(session.complete(it, null)) }
        assertTrue(session.status.value.ready)
    }
}
