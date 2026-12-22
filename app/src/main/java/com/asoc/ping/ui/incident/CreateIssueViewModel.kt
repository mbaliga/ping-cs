package com.asoc.ping.ui.incident

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.di.AppContainer
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IssueDraft
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.ui.reply.GithubIssue
import com.asoc.ping.ui.reply.Outbound
import com.asoc.ping.ui.reply.ReplySender
import com.asoc.ping.ui.reply.SendOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CreateIssueUi(
    val incident: Incident? = null,
    val repos: List<String> = emptyList(),
    val repo: String? = null,
    val title: String = "",
    val body: String = "",
    val pending: Outbound? = null,
    val checking: Boolean = false,
    val sending: Boolean = false,
    val outcome: SendOutcome? = null,
    val loaded: Boolean = false,
)

/** "Create issue from incident": step 1 [requestCreate] only stores the text; step 2 [confirmAndCreate] (dialog button) posts it once. */
class CreateIssueViewModel(private val incidentId: String, private val c: AppContainer) : ViewModel() {
    private val sender = ReplySender(c.playReviewRepository, c.gitHubReplyRepository)
    private val _ui = MutableStateFlow(CreateIssueUi())
    val ui: StateFlow<CreateIssueUi> = _ui.asStateFlow()

    init {
        viewModelScope.launch { sender.pending.collect { p -> _ui.update { it.copy(pending = p) } } }
        viewModelScope.launch {
            val incident = c.incidentRepository.getById(incidentId)
            val signals = if (incident != null) c.signalRepository.getByIncidentId(incidentId) else emptyList()
            val repos = incident?.let { c.projectRepository.sources(it.projectId) }.orEmpty()
                .filter { it.kind == SourceKind.GITHUB_REPO && it.enabled }.map { it.value }
            _ui.update {
                it.copy(
                    incident = incident, repos = repos, repo = repos.firstOrNull(), loaded = true,
                    title = incident?.let(IssueDraft::title).orEmpty(),
                    body = incident?.let { i -> IssueDraft.body(i, signals) }.orEmpty(),
                )
            }
        }
    }

    fun setRepo(r: String) = _ui.update { it.copy(repo = r, outcome = null) }
    fun setTitle(t: String) = _ui.update { it.copy(title = t, outcome = null) }
    fun setBody(b: String) = _ui.update { it.copy(body = b, outcome = null) }

    fun requestCreate() {
        val s = _ui.value
        val full = s.repo ?: return
        val (owner, repo) = full.split("/", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        if (owner.isBlank() || repo.isBlank() || s.title.isBlank()) return
        viewModelScope.launch {
            _ui.update { it.copy(checking = true, outcome = null) }
            val pub = withContext(Dispatchers.IO) { c.gitHubWriteClient.isPublic(owner, repo) }
            sender.request(GithubIssue(incidentId, owner, repo, s.title.trim(), s.body, pub))
            _ui.update { it.copy(checking = false) }
        }
    }

    fun cancel() = sender.cancel()

    /** Called only from the confirm dialog's button. Creates exactly the issue the dialog showed. */
    fun confirmAndCreate() {
        viewModelScope.launch {
            _ui.update { it.copy(sending = true) }
            val r = sender.confirmAndSend()
            // The new issue becomes this incident's linked issue, so its state follows on each sync.
            if (r is SendOutcome.Sent) {
                r.url?.let { com.asoc.ping.data.plan.IssueRefs.parse(it, null) }?.let { (repo, number) -> c.planStore.linkIssue(incidentId, repo, number, r.url, "open") }
            }
            _ui.update { it.copy(sending = false, outcome = r) }
        }
    }
}
