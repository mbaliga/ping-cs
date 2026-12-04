package com.asoc.ping.ui.incident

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
}
