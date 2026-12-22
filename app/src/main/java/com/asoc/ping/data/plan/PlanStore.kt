package com.asoc.ping.data.plan

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The release plan, feedback kinds and linked issues: small, local, non-secret, observable. Kept beside
 * macros and snoozes rather than in Room so clustering (which rewrites incident rows) can never drop it,
 * and so the export schema stays untouched. [load]/[save] are the persistence (shared preferences in the app).
 */
class PlanStore(private val load: () -> String?, private val save: (String) -> Unit, private val now: () -> Long = { System.currentTimeMillis() }) {
    private val _state = MutableStateFlow(PlanState.decode(load()))
    val state: StateFlow<PlanState> = _state.asStateFlow()

    private fun edit(incidentId: String, f: (IncidentPlan) -> IncidentPlan) {
        val s = _state.value
        val p = f(s.of(incidentId))
        set(s.copy(incidents = if (p.isEmpty) s.incidents - incidentId else s.incidents + (incidentId to p)))
    }

    private fun set(s: PlanState) { _state.value = s; save(PlanState.encode(s)) }

    fun setKind(incidentId: String, kind: FeedbackKind?) = edit(incidentId) { it.copy(kind = kind) }
    fun setSlot(incidentId: String, slot: PlanSlot?) = edit(incidentId) { it.copy(slot = slot) }

    fun setNext(projectId: String, version: String, notes: String) {
        val s = _state.value
        val n = NextRelease(version.trim(), notes.trim())
        set(s.copy(next = if (n.version.isEmpty() && n.notes.isEmpty()) s.next - projectId else s.next + (projectId to n)))
    }

    fun linkIssue(incidentId: String, repo: String, number: Int, url: String? = null, state: String? = null) =
        edit(incidentId) { it.copy(issue = LinkedIssue(repo, number, url?.takeIf { u -> u.isNotBlank() } ?: IssueRefs.url(repo, number), state, if (state != null) now() else null)) }

    fun unlinkIssue(incidentId: String) = edit(incidentId) { it.copy(issue = null) }

    fun recordIssueState(incidentId: String, state: String) =
        edit(incidentId) { p -> p.issue?.let { p.copy(issue = it.copy(state = state, checkedAt = now())) } ?: p }

    /**
     * After a release ships: the shipped incidents leave Next, and the next release starts empty.
     * Kinds and linked issues stay with the incidents.
     */
    fun shipped(projectId: String, incidentIds: Collection<String>) {
        val s = _state.value
        val incidents = s.incidents.mapValues { (id, p) -> if (id in incidentIds && p.slot == PlanSlot.NEXT) p.copy(slot = null) else p }.filterValues { !it.isEmpty }
        set(s.copy(incidents = incidents, next = s.next - projectId))
    }

    /** When incidents merge, the survivor keeps the strongest plan of the group. */
    fun carryOnMerge(survivorId: String, mergedIds: Collection<String>) {
        val s = _state.value
        val group = (mergedIds + survivorId).mapNotNull { s.incidents[it] }
        if (group.isEmpty()) return
        val survivor = s.of(survivorId)
        val carried = survivor.copy(
            kind = survivor.kind ?: group.firstNotNullOfOrNull { it.kind },
            slot = when {
                group.any { it.slot == PlanSlot.NEXT } -> PlanSlot.NEXT
                group.any { it.slot == PlanSlot.LATER } -> PlanSlot.LATER
                else -> null
            },
            issue = survivor.issue ?: group.firstNotNullOfOrNull { it.issue },
        )
        set(s.copy(incidents = s.incidents - mergedIds.toSet() + (survivorId to carried)))
    }
}
