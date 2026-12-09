package com.stackbleedctrl.pollen.tasks

import org.junit.Assert.*
import org.junit.Test

class CoordinateResultBindingTest {
    private val request = AlphaTaskState("request", "REQUEST_COORDINATES", targetPeerLabel = "Motorola",
        targetSessionId = "approved connection", status = TaskStatus.PENDING, createdAt = 100)

    @Test fun onlyThePendingRequestOnItsOriginalSessionCanPublishAResult() {
        fun accepts(task: AlphaTaskState? = request, id: String = "request", sender: String = "Motorola",
                    session: String = "approved connection", now: Long = 101) =
            task.acceptsPrivateResult(id, sender, session, now, 60_000L)
        assertTrue(accepts())
        assertFalse(accepts(task = null))
        assertFalse(accepts(id = "unrelated"))
        assertFalse(accepts(sender = "other phone"))
        assertFalse(accepts(session = "new connection"))
        assertFalse(accepts(now = 60_101))
        assertFalse(accepts(task = request.copy(status = TaskStatus.FAILED)))
        assertFalse(accepts(task = request.copy(status = TaskStatus.COMPLETED)))
    }
}
