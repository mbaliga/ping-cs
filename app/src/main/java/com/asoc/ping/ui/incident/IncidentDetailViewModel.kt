package com.asoc.ping.ui.incident

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.data.db.entities.SuggestionEntity
import com.asoc.ping.data.plan.FeedbackKind
import com.asoc.ping.data.plan.IncidentPlan
import com.asoc.ping.data.plan.IssueRefs
import com.asoc.ping.data.plan.PlanSlot
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.di.AppContainer
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IncidentDetailUiState(
    val incident: Incident? = null,
    val signals: List<Signal> = emptyList(),
    val others: List<Incident> = emptyList(),
    val suggestions: List<SuggestionEntity> = emptyList(),
    val selectedForSplit: Set<String> = emptySet(),
    val aiConfigured: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val isLoading: Boolean = true,
    val projectName: String? = null,
    /** Kind, release slot and linked issue (local plan). */
    val plan: IncidentPlan = IncidentPlan(),
    /** The project's next release version, if typed ("" if not). */
    val nextVersion: String = "",
    /** The project's first GitHub repo, so "#12" can be linked without typing the repo. */
    val defaultRepo: String? = null,
    val checkingIssue: Boolean = false,
)

class IncidentDetailViewModel(private val incidentId: String, private val c: AppContainer) : ViewModel(), ThreadActions {
    private val _ui = MutableStateFlow(IncidentDetailUiState())
    override val uiState: StateFlow<IncidentDetailUiState> = _ui.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            c.planStore.state.collect { st ->
                _ui.update { s -> s.copy(plan = st.of(incidentId), nextVersion = s.incident?.let { st.nextOf(it.projectId).version }.orEmpty()) }
            }
        }
        viewModelScope.launch {
            // Read a linked issue's state once when the Thread opens, unless GitHub already said closed.
            val issue = c.planStore.state.value.of(incidentId).issue
            if (issue != null && issue.state != "closed") c.linkedIssueRefresher.refreshOne(incidentId)
        }
        viewModelScope.launch {
            c.database.governanceDao().observePending().collect { all ->
                _ui.update { s -> s.copy(suggestions = all.filter { it.targetId == incidentId || it.targetId.split("+").contains(incidentId) }) }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val incident = c.incidentRepository.getById(incidentId)
            val signals = if (incident != null) c.signalRepository.getByIncidentId(incidentId) else emptyList()
            val others = incident?.let { inc ->
                c.incidentRepository.getForProject(inc.projectId).filter { it.id != incidentId && it.status != IncidentStatus.MERGED }
            }.orEmpty()
            val projectName = incident?.let { c.projectRepository.find(it.projectId)?.name }
            val defaultRepo = incident?.let { inc -> c.projectRepository.sources(inc.projectId).firstOrNull { it.kind == SourceKind.GITHUB_REPO }?.value }
            val st = c.planStore.state.value
            _ui.update {
                it.copy(
                    incident = incident, signals = signals.sortedBy { s -> s.createdAt }, others = others, aiConfigured = c.suggestionService.isConfigured,
                    isLoading = false, projectName = projectName, defaultRepo = defaultRepo, plan = st.of(incidentId),
                    nextVersion = incident?.let { inc -> st.nextOf(inc.projectId).version }.orEmpty(),
                )
            }
        }
    }

    private fun act(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() } catch (e: Exception) { _ui.update { it.copy(message = e.message ?: "Failed") } }
        refresh()
    }

    override fun setSeverity(severity: Severity) { act { c.incidentRepository.updateSeverity(incidentId, severity) } }
    override fun setStatus(status: IncidentStatus) { act { c.incidentRepository.updateStatus(incidentId, status) } }
    override fun markRecurringOf(otherId: String) { act { c.incidentRepository.markRecurring(incidentId, otherId) } }
    override fun mergeWith(otherId: String) {
        act {
            val ids = listOf(incidentId, otherId)
            c.incidentRepository.merge(ids)?.let { survivor -> c.planStore.carryOnMerge(survivor.id, ids - survivor.id) }
        }
    }

    override fun toggleSplit(sourceKey: String) { _ui.update { it.copy(selectedForSplit = if (sourceKey in it.selectedForSplit) it.selectedForSplit - sourceKey else it.selectedForSplit + sourceKey) } }

    override fun splitOut(onDone: (String?) -> Unit) {
        val keys = _ui.value.selectedForSplit.toList()
        viewModelScope.launch {
            val created = try { c.incidentRepository.split(incidentId, keys) } catch (e: Exception) { null }
            _ui.update { it.copy(selectedForSplit = emptySet()) }
            refresh()
            onDone(created?.id)
        }
    }

    override fun runTriage() {
        val inc = _ui.value.incident ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, message = null) }
            try { c.suggestionService.suggestTriage(inc) } catch (e: Exception) { _ui.update { it.copy(message = "AI triage failed: ${e.message}") } }
            _ui.update { it.copy(busy = false) }
        }
    }

    override fun runMergeSuggestions() {
        val inc = _ui.value.incident ?: return
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, message = null) }
            try {
                val n = c.suggestionService.suggestMerges(inc.projectId).size
                _ui.update { it.copy(message = if (n == 0) "No merge candidates found" else "$n merge suggestion(s) added") }
            } catch (e: Exception) { _ui.update { it.copy(message = "AI merge check failed: ${e.message}") } }
            _ui.update { it.copy(busy = false) }
        }
    }

    override fun accept(id: String) { act { c.suggestionService.accept(id) } }
    override fun reject(id: String) { act { c.suggestionService.reject(id) } }
    override fun consumeMessage() { _ui.update { it.copy(message = null) } }

    override fun setKind(kind: FeedbackKind?) = c.planStore.setKind(incidentId, kind)
    override fun setSlot(slot: PlanSlot?) = c.planStore.setSlot(incidentId, slot)

    override fun linkIssue(ref: String) {
        val parsed = IssueRefs.parse(ref, _ui.value.defaultRepo)
        if (parsed == null) { _ui.update { it.copy(message = "Type the issue as owner/repo#12, #12 or its GitHub link") }; return }
        c.planStore.linkIssue(incidentId, parsed.first, parsed.second)
        refreshIssue()
    }

    override fun unlinkIssue() = c.planStore.unlinkIssue(incidentId)

    override fun refreshIssue() {
        viewModelScope.launch {
            _ui.update { it.copy(checkingIssue = true) }
            val ok = c.linkedIssueRefresher.refreshOne(incidentId)
            _ui.update { it.copy(checkingIssue = false, message = if (ok) it.message else "Couldn't read the issue from GitHub. Check the token in Settings, or try again.") }
        }
    }
}
