package com.asoc.ping.ui.incident

import com.asoc.ping.data.plan.FeedbackKind
import com.asoc.ping.data.plan.PlanSlot
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Severity
import kotlinx.coroutines.flow.StateFlow

/** What the incident Thread reads and asks for. [IncidentDetailViewModel] implements it; screenshot tests pass a fake. */
interface ThreadActions {
    val uiState: StateFlow<IncidentDetailUiState>
    fun setSeverity(severity: Severity)
    fun setStatus(status: IncidentStatus)
    fun markRecurringOf(otherId: String)
    fun mergeWith(otherId: String)
    fun toggleSplit(sourceKey: String)
    fun splitOut(onDone: (String?) -> Unit)
    fun runTriage()
    fun runMergeSuggestions()
    fun accept(id: String)
    fun reject(id: String)
    fun consumeMessage()
    /** Plan (local only): what kind of feedback this is, and where it sits in the release plan. */
    fun setKind(kind: FeedbackKind?)
    fun setSlot(slot: PlanSlot?)
    /** Links an existing GitHub issue: "owner/repo#12", "#12" (this project's repo) or an issue URL. Read-only. */
    fun linkIssue(ref: String)
    fun unlinkIssue()
    /** Reads the linked issue's open/closed state from GitHub (a GET; nothing is written). */
    fun refreshIssue()
}
