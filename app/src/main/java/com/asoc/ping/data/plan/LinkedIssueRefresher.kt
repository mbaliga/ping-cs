package com.asoc.ping.data.plan

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the open/closed state of every linked issue that isn't known closed. Read-only GETs; a failure
 * leaves the last known state as it was. Runs after each sync and when a Thread opens.
 */
class LinkedIssueRefresher(
    private val store: PlanStore,
    private val fetchState: (repo: String, number: Int) -> String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Returns how many issues it read. */
    suspend fun refreshAll(): Int {
        val todo = store.state.value.incidents.filter { (_, p) -> p.issue != null && p.issue.state != "closed" }
        var n = 0
        for ((id, p) in todo) if (refresh(id, p.issue!!)) n++
        return n
    }

    suspend fun refreshOne(incidentId: String): Boolean = store.state.value.of(incidentId).issue?.let { refresh(incidentId, it) } ?: false

    private suspend fun refresh(incidentId: String, issue: LinkedIssue): Boolean = try {
        val state = withContext(io) { fetchState(issue.repo, issue.number) }
        store.recordIssueState(incidentId, state)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}
