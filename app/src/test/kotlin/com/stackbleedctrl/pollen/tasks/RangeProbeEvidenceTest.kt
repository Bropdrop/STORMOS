package com.stackbleedctrl.pollen.tasks

import org.junit.Assert.*
import org.junit.Test

class RangeProbeEvidenceTest {
    @Test fun requiresSuccessfulSubmissionAndMatchingFreshResult() {
        val run = RangeProbeEvidence("sender", "Hall", 3, 8_000)
        run.begin("first", "MESH_ECHO", 10_000)
        run.begin("second", "MESH_ECHO", 12_000)
        run.begin("third", "NODE_HEALTH", 15_000)
        run.submission("first", true)
        run.submission("second", false)
        fun reply(id: String = "first", type: String = "MESH_ECHO", node: String = "remote",
                  label: String? = "Hall", to: String? = null, success: Boolean = true, time: Long = 16_000) =
            run.reply(id, type, node, label, to, success, time)

        reply(id = "ordinary-task")
        reply(type = "NODE_HEALTH")
        reply(node = "sender")
        reply(node = "")
        reply(label = null)
        reply(label = "Other phone")
        reply(to = "another recipient")
        reply(success = false)
        reply(time = 9_999)
        reply(time = 18_001)
        reply(id = "second")
        assertTrue(run.returnedIds.isEmpty())
        reply(to = "sender", time = 18_000)
        reply()
        assertEquals(listOf("first"), run.returnedIds)
        assertEquals(1, run.submittedCount)
        reply(id = "third", type = "NODE_HEALTH", node = "other-node")
        run.submission("third", true)
        assertEquals(listOf("first"), run.returnedIds)
        reply(id = "third", type = "NODE_HEALTH")
        assertEquals(listOf("first", "third"), run.returnedIds)
        assertEquals(2, run.submittedCount)
    }

    @Test fun handlesFastReplyFinishAndSubsequentRun() {
        val first = RangeProbeEvidence("sender", null, 2, 8000)
        first.begin("previous", "MESH_ECHO", 0)
        first.reply("previous", "MESH_ECHO", "contact", null, null, true, 1)
        assertTrue(first.returnedIds.isEmpty())
        first.submission("previous", true)
        assertEquals(listOf("previous"), first.returnedIds)
        first.begin("late", "MESH_ECHO", 20)
        first.submission("late", true)
        first.finish()
        first.reply("late", "MESH_ECHO", "contact", null, null, true, 30)
        assertEquals(listOf("previous"), first.returnedIds)

        val next = RangeProbeEvidence("sender", null, 1, 8000)
        next.begin("new", "MESH_ECHO", 40)
        next.submission("new", true)
        next.reply("previous", "MESH_ECHO", "contact", null, null, true, 41)
        assertTrue(next.returnedIds.isEmpty())
    }
}
