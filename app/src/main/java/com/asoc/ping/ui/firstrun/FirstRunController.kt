package com.asoc.ping.ui.firstrun

import com.asoc.ping.data.credentials.CredentialStore
import com.asoc.ping.data.db.dao.ProjectDao
import com.asoc.ping.data.github.GitHubRepoClient
import com.asoc.ping.data.github.GitHubRepoDto
import com.asoc.ping.data.mail.MailboxKind
import com.asoc.ping.data.mail.MailboxSetup
import com.asoc.ping.data.project.ProjectRepository
import com.asoc.ping.data.sync.PlainErrors
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.SourceKind
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The logic behind the guided first run, free of Android types so it can be tested on the JVM. */
class FirstRunController(
    private val projects: ProjectRepository,
    private val projectDao: ProjectDao,
    private val credentials: CredentialStore,
    private val repoClient: GitHubRepoClient,
    private val io: CoroutineDispatcher,
) {
    sealed interface RepoResult {
        data class Repos(val repos: List<GitHubRepoDto>) : RepoResult
        data class Failed(val message: String) : RepoResult
    }

    suspend fun createProject(name: String, playPackage: String): Project? {
        if (name.isBlank()) return null
        val p = projects.create(name)
        if (playPackage.isNotBlank()) projects.addSource(p.id, SourceKind.PLAY_PACKAGE, playPackage)
        return p
    }

    /** Checks the token by listing repos; saves it only when GitHub accepts it. */
    suspend fun connectGithub(token: String): RepoResult {
        val t = token.trim()
        if (t.isEmpty()) return RepoResult.Failed("Paste the token first.")
        return try {
            val repos = withContext(io) { repoClient.listRepos(t) }
            credentials.putGithubToken(t)
            RepoResult.Repos(repos)
        } catch (e: Exception) {
            RepoResult.Failed(PlainErrors.describe(e))
        }
    }

    suspend fun chooseRepo(projectId: String, fullName: String) {
        projects.addSource(projectId, SourceKind.GITHUB_REPO, fullName)
    }

    /** Adds an IMAP mailbox; a non-blank [filter] routes matching mail to [projectId]. Returns the mailbox id or null. */
    suspend fun addImapMailbox(
        projectId: String, label: String, host: String, port: Int, user: String, appPassword: String, filter: String,
    ): String? {
        val id = MailboxSetup.add(projectDao, credentials, label.ifBlank { "Support" }, MailboxKind.IMAP, host, port, user, "INBOX", appPassword)
        if (id != null && filter.isNotBlank()) projects.addSource(projectId, SourceKind.MAILBOX_FILTER, filter)
        return id
    }
}
