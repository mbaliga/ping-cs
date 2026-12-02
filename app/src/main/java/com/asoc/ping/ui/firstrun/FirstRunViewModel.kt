package com.asoc.ping.ui.firstrun

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.data.db.entities.SourceHealthEntity
import com.asoc.ping.data.github.GitHubRepoDto
import com.asoc.ping.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FirstRunStep { PROJECT, GITHUB, MAIL, SYNC }

data class FirstRunUi(
    val step: FirstRunStep = FirstRunStep.PROJECT,
    val projectId: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val repos: List<GitHubRepoDto> = emptyList(),
    val githubConnected: Boolean = false,
    val chosenRepo: String? = null,
    val mailboxAdded: Boolean = false,
    val syncSummary: String? = null,
    val health: List<SourceHealthEntity> = emptyList(),
)

class FirstRunViewModel(private val c: AppContainer) : ViewModel() {
    private val controller = FirstRunController(
        c.projectRepository, c.database.projectDao(), c.credentialStore, c.gitHubRepoClient, Dispatchers.IO,
    )
    private val _ui = MutableStateFlow(FirstRunUi())
    val ui: StateFlow<FirstRunUi> = _ui.asStateFlow()

    private fun go(step: FirstRunStep) = _ui.update { it.copy(step = step, error = null) }

    fun createProject(name: String, playPackage: String) {
        if (name.isBlank()) { _ui.update { it.copy(error = "Give the project a name.") }; return }
        viewModelScope.launch {
            val p = controller.createProject(name, playPackage) ?: return@launch
            c.selectProject(p.id)
            _ui.update { it.copy(projectId = p.id, step = FirstRunStep.GITHUB, error = null) }
        }
    }

    fun connectGithub(token: String) {
        _ui.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val r = controller.connectGithub(token)) {
                is FirstRunController.RepoResult.Repos -> _ui.update {
                    it.copy(busy = false, githubConnected = true, repos = r.repos, error = if (r.repos.isEmpty()) "The token works but sees no repositories with issues. Give it access to the repos you want, or skip this step." else null)
                }
                is FirstRunController.RepoResult.Failed -> _ui.update { it.copy(busy = false, error = r.message) }
            }
        }
    }

    fun chooseRepo(fullName: String) {
        val pid = _ui.value.projectId ?: return
        viewModelScope.launch {
            controller.chooseRepo(pid, fullName)
            _ui.update { it.copy(chosenRepo = fullName, step = FirstRunStep.MAIL, error = null) }
        }
    }

    fun setGuidance(g: com.asoc.ping.ui.guidance.Guidance) = c.setGuidance(g)

    fun skipGithub() = go(FirstRunStep.MAIL)

    fun addMailbox(host: String, port: Int, user: String, appPassword: String, filter: String) {
        val pid = _ui.value.projectId ?: return
        viewModelScope.launch {
            val id = controller.addImapMailbox(pid, "Support", host, port, user, appPassword, filter)
            if (id == null) _ui.update { it.copy(error = "Fill in the server and username.") }
            else _ui.update { it.copy(mailboxAdded = true, step = FirstRunStep.SYNC, error = null) }
        }
    }

    fun skipMail() = go(FirstRunStep.SYNC)

    fun runFirstSync() {
        _ui.update { it.copy(busy = true, syncSummary = null, error = null) }
        viewModelScope.launch {
            val summary = try { c.pollCoordinator.syncAll().summary() } catch (e: Exception) { "Sync failed: ${e.message}" }
            val health = c.database.sourceHealthDao().observeAll().first()
            _ui.update { it.copy(busy = false, syncSummary = summary, health = health) }
        }
    }

    /** Finish or skip: either way the guided path never reappears. */
    fun finish() { c.settingsStore.firstRunDismissed = true }
}
