package com.stackbleedctrl.pollen.tasks

/** Per-run correlation. Calls come from the view model's main dispatcher; times are elapsed milliseconds. */
internal class RangeProbeEvidence(
    private val localNode: String,
    val expectedLabel: String?,
    private val limit: Int,
    private val timeoutMs: Long
) {
    private data class Attempt(
        val type: String, val started: Long, var submitted: Boolean? = null,
        var candidateNode: String? = null, var returned: Boolean = false
    )
    private val attempts = linkedMapOf<String, Attempt>()
    private var closed = false
    var responder: String? = null
        private set
    val submittedCount get() = attempts.values.count { it.submitted == true }
    val returnedIds get() = attempts.filterValues { it.returned }.keys.toList()

    fun begin(id: String, type: String, elapsed: Long) {
        check(!closed && attempts.size < limit && id !in attempts)
        attempts[id] = Attempt(type, elapsed)
    }

    fun submission(id: String, sent: Boolean) {
        val attempt = attempts[id] ?: return
        if (closed || attempt.submitted != null) return
        attempt.submitted = sent
        confirm(attempt)
    }

    fun reply(id: String, type: String?, sender: String, label: String?, destination: String?,
              successful: Boolean, elapsed: Long): Boolean {
        val attempt = attempts[id] ?: return false
        if (closed || !successful || attempt.returned || attempt.submitted == false ||
            attempt.type != type || elapsed < attempt.started || elapsed - attempt.started > timeoutMs) return false
        if (sender.isBlank() || sender == localNode || (!destination.isNullOrBlank() && destination != localNode)) return false
        if (expectedLabel != null && expectedLabel != label) return false
        if (responder != null && responder != sender) return false
        // A quick response can reach the main thread before the transport submission callback.
        attempt.candidateNode = sender
        confirm(attempt)
        return attempt.returned
    }

    private fun confirm(attempt: Attempt) {
        val sender = attempt.candidateNode ?: return
        if (attempt.submitted == true && (responder == null || responder == sender)) {
            responder = sender
            attempt.returned = true
        }
    }

    fun finish() { closed = true }
}
