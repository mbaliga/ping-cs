package com.asoc.ping.data.sync

import com.asoc.ping.data.credentials.CredentialStore
import com.asoc.ping.data.github.GitHubIssuePollRepository
import com.asoc.ping.data.mail.MailPollRepository
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.data.project.ProjectRepository
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.domain.repository.IncidentRepository

data class SyncReport(val polled: Int, val failures: List<String>) {
    val ok get() = failures.isEmpty()
    fun summary() = if (ok) "Synced $polled source(s)" else "Synced $polled source(s); ${failures.size} failed: ${failures.joinToString("; ")}"
}

/** Fans out one sync pass over every enabled source of every project, then clusters. */
class PollCoordinator(
    private val projects: ProjectRepository,
    private val github: GitHubIssuePollRepository,
    private val play: PlayReviewRepository,
    private val mail: MailPollRepository,
    private val incidents: IncidentRepository,
    private val credentials: CredentialStore,
    private val health: SourceHealthRecorder? = null,
) {
    suspend fun syncAll(): SyncReport {
        var polled = 0
        val failures = mutableListOf<String>()
        for (source in projects.allEnabledSources()) {
            try {
                when (source.kind) {
                    SourceKind.GITHUB_REPO -> {
                        val (owner, repo) = source.value.split("/", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                        if (owner.isBlank() || repo.isBlank()) continue
                        github.pollRepo(owner, repo, source.projectId); polled++
                        health?.success(SourceKeys.github(source.value))
                    }
                    SourceKind.PLAY_PACKAGE -> {
                        if (!credentials.hasPlayServiceAccountKey()) {
                            failures += "Play: no service-account key"
                            health?.failure(SourceKeys.play(source.value), "No Play service-account key is saved. Import the key file in Settings.")
                            continue
                        }
                        play.pollRecentReviews(source.value, source.projectId); polled++
                        health?.success(SourceKeys.play(source.value))
                    }
                    SourceKind.MAILBOX_FILTER -> Unit // mail is polled per mailbox, below
                }
            } catch (e: Exception) {
                failures += "${source.kind.name.lowercase()} ${source.value}: ${e.message ?: e::class.simpleName}"
                val key = when (source.kind) {
                    SourceKind.GITHUB_REPO -> SourceKeys.github(source.value)
                    SourceKind.PLAY_PACKAGE -> SourceKeys.play(source.value)
                    SourceKind.MAILBOX_FILTER -> null
                }
                if (key != null) health?.failure(key, e)
            }
        }
        try {
            polled += mail.pollAll(failures, health)
        } catch (e: Exception) {
            failures += "mail: ${e.message ?: e::class.simpleName}"
        }
        incidents.runClustering()
        return SyncReport(polled, failures)
    }
}
