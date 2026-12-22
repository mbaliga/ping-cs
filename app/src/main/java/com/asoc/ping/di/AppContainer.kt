package com.asoc.ping.di

import android.content.Context
import androidx.room.Room
import com.asoc.ping.data.credentials.CredentialStore
import com.asoc.ping.data.credentials.KeystoreCredentialStore
import com.asoc.ping.data.db.AppDatabase
import com.asoc.ping.data.export.IssuesManifestExporter
import com.asoc.ping.data.github.GitHubIssuePollRepository
import com.asoc.ping.data.github.GitHubIssuePollingClient
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.data.play.PlayReviewsApiClient
import com.asoc.ping.data.play.PlayServiceAccountAuth
import com.asoc.ping.data.settings.AppSettingsStore
import com.asoc.ping.domain.repository.IncidentRepository
import com.asoc.ping.domain.repository.SignalRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient

/**
 * A small, manual dependency container (no DI framework). Kept deliberately simple for this V1
 * so the dependency graph is easy to read end to end in one file; a framework like Hilt can be
 * introduced later if the graph grows.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    /** Currently selected project id (null until the first project exists). */
    val selectedProject: kotlinx.coroutines.flow.MutableStateFlow<String?> by lazy {
        kotlinx.coroutines.flow.MutableStateFlow(settingsStore.selectedProjectId)
    }

    fun selectProject(id: String?) {
        settingsStore.selectedProjectId = id
        selectedProject.value = id
    }

    val credentialStore: CredentialStore by lazy { KeystoreCredentialStore(appContext) }

    val settingsStore: AppSettingsStore by lazy { AppSettingsStore(appContext) }

    /** Macros, tone line, releases and Inbox snoozes. */
    val macroStore: com.asoc.ping.data.macros.MacroStore by lazy { com.asoc.ping.data.macros.MacroStore(settingsStore) }

    /** Release plan, feedback kinds and linked issues (local, observable). */
    val planStore: com.asoc.ping.data.plan.PlanStore by lazy {
        com.asoc.ping.data.plan.PlanStore(load = { settingsStore.planJson }, save = { settingsStore.planJson = it })
    }

    /** Reads linked issues' open/closed state from GitHub (GET only). */
    val linkedIssueRefresher: com.asoc.ping.data.plan.LinkedIssueRefresher by lazy {
        com.asoc.ping.data.plan.LinkedIssueRefresher(planStore, fetchState = { repo, n -> gitHubRepoClient.issueState(repo, n, credentialStore.getGithubToken()) })
    }

    /** The Guidance dial, observable so the whole UI follows a change made in Settings. */
    val guidance: kotlinx.coroutines.flow.MutableStateFlow<com.asoc.ping.ui.guidance.Guidance> by lazy {
        kotlinx.coroutines.flow.MutableStateFlow(com.asoc.ping.ui.guidance.Guidance.parse(settingsStore.guidance))
    }

    fun setGuidance(g: com.asoc.ping.ui.guidance.Guidance) { settingsStore.guidance = g.name; guidance.value = g }

    /** Haptics on/off, observable; applied to the Compose root view, which Hyle's haptics respect. */
    val haptics: kotlinx.coroutines.flow.MutableStateFlow<Boolean> by lazy { kotlinx.coroutines.flow.MutableStateFlow(settingsStore.haptics) }
    fun setHaptics(on: Boolean) { settingsStore.haptics = on; haptics.value = on }

    val database: AppDatabase by lazy {
        Room.databaseBuilder(appContext, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
            .addMigrations(com.asoc.ping.data.db.Migrations.MIGRATION_1_2, com.asoc.ping.data.db.Migrations.MIGRATION_2_3, com.asoc.ping.data.db.Migrations.MIGRATION_3_4)
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val signalRepository: SignalRepository by lazy { SignalRepository(database.signalDao()) }

    val incidentRepository: IncidentRepository by lazy {
        IncidentRepository(database.incidentDao(), database.signalDao())
    }

    private val gitHubIssuePollingClient: GitHubIssuePollingClient by lazy {
        GitHubIssuePollingClient(okHttpClient, tokenProvider = { credentialStore.getGithubToken() })
    }

    val projectRepository: com.asoc.ping.data.project.ProjectRepository by lazy {
        com.asoc.ping.data.project.ProjectRepository(database.projectDao())
    }

    val mailPollRepository: com.asoc.ping.data.mail.MailPollRepository by lazy {
        val imap = com.asoc.ping.data.mail.ImapMailSource()
        val gmail = com.asoc.ping.data.mail.GmailMailSource(okHttpClient)
        com.asoc.ping.data.mail.MailPollRepository(
            database.projectDao(), signalRepository, credentialStore,
            sourceFor = { kind -> if (kind == com.asoc.ping.data.mail.MailboxKind.GMAIL) gmail else imap },
        )
    }

    /** True on a fresh install; see [com.asoc.ping.ui.firstrun.FirstRunPolicy]. */
    suspend fun needsFirstRun(): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        projectRepository.ensureDefaults(settingsStore) // migrate a pre-multi-project install before judging it fresh
        val userProjects = projectRepository.projects().count { it.id != com.asoc.ping.domain.model.INBOX_PROJECT_ID }
        val boxes = database.projectDao().observeMailboxes().first().size
        com.asoc.ping.ui.firstrun.FirstRunPolicy.needed(userProjects, boxes, credentialStore.hasGithubToken(), settingsStore.firstRunDismissed)
    }

    val gitHubWriteClient: com.asoc.ping.data.github.GitHubWriteClient by lazy {
        com.asoc.ping.data.github.GitHubWriteClient(okHttpClient, tokenProvider = { credentialStore.getGithubToken() })
    }

    val gitHubReplyRepository: com.asoc.ping.data.github.GitHubReplyRepository by lazy {
        com.asoc.ping.data.github.GitHubReplyRepository(gitHubWriteClient, signalRepository, database.governanceDao())
    }

    val sourceHealthRecorder: com.asoc.ping.data.sync.SourceHealthRecorder by lazy {
        com.asoc.ping.data.sync.SourceHealthRecorder(database.sourceHealthDao())
    }

    val gitHubRepoClient: com.asoc.ping.data.github.GitHubRepoClient by lazy {
        com.asoc.ping.data.github.GitHubRepoClient(okHttpClient)
    }

    val pollCoordinator: com.asoc.ping.data.sync.PollCoordinator by lazy {
        com.asoc.ping.data.sync.PollCoordinator(
            projectRepository, gitHubIssuePollRepository, playReviewRepository, mailPollRepository, incidentRepository, credentialStore,
            health = sourceHealthRecorder, pollHealth = pollHealthStore,
            afterSync = { linkedIssueRefresher.refreshAll() },
        )
    }

    /**
     * Per-channel sync outcomes for the "Sync status" widget. Lives in noBackupFilesDir (never in a
     * cloud backup); holds times and counts only. (Per-source plain-words health for Settings is
     * [sourceHealthRecorder]; the widget deliberately never sees source names.)
     */
    val pollHealthStore: com.asoc.ping.data.sync.PollHealthStore by lazy {
        com.asoc.ping.data.sync.PollHealthStore(
            java.io.File(appContext.noBackupFilesDir, "poll_health.json"),
            onChanged = { com.asoc.ping.widget.CsWidgets.requestRefresh() },
        )
    }

    /** Read-only source of everything the home-screen widgets show. */
    val widgetSnapshotLoader: com.asoc.ping.widget.WidgetSnapshotLoader by lazy {
        com.asoc.ping.widget.WidgetSnapshotLoader(
            database.widgetDao(),
            pollHealth = { pollHealthStore.read() },
            pollIntervalMinutes = { settingsStore.pollIntervalMinutes },
        )
    }

    /** The configured model provider, or null (every AI entry point is then disabled). */
    fun currentProvider(): com.asoc.ping.domain.ai.ModelProvider? {
        val preset = settingsStore.aiPreset?.let { runCatching { com.asoc.ping.domain.ai.ProviderPreset.valueOf(it) }.getOrNull() }
            ?: return null
        val cfg = com.asoc.ping.domain.ai.ProviderConfig(
            preset,
            settingsStore.aiBaseUrl?.takeIf { it.isNotBlank() } ?: preset.baseUrl,
            settingsStore.aiModel?.takeIf { it.isNotBlank() } ?: preset.defaultModel,
        )
        if (!preset.local && credentialStore.getSecret(AI_KEY).isNullOrBlank()) return null
        return com.asoc.ping.domain.ai.createProvider(okHttpClient, cfg, apiKey = { credentialStore.getSecret(AI_KEY) })
    }

    val suggestionService: com.asoc.ping.domain.ai.SuggestionService by lazy {
        com.asoc.ping.domain.ai.SuggestionService(
            provider = { currentProvider() }, dao = database.governanceDao(),
            incidents = incidentRepository, signals = signalRepository,
            tone = { settingsStore.toneLine },
        )
    }

    val gitHubIssuePollRepository: GitHubIssuePollRepository by lazy {
        GitHubIssuePollRepository(gitHubIssuePollingClient, database.checkpointDao(), signalRepository)
    }

    private val playServiceAccountAuth: PlayServiceAccountAuth by lazy { PlayServiceAccountAuth(okHttpClient) }

    fun playServiceAccountAuthForValidation(): PlayServiceAccountAuth = playServiceAccountAuth

    private val playReviewsApiClient: PlayReviewsApiClient by lazy {
        // Ask Google to translate reviews into the phone's language; the original stays the signal body.
        PlayReviewsApiClient(okHttpClient, playServiceAccountAuth, translationLanguage = { java.util.Locale.getDefault().language })
    }

    val playReviewRepository: PlayReviewRepository by lazy {
        PlayReviewRepository(
            playReviewsApiClient,
            playServiceAccountAuth,
            credentialStore,
            database.checkpointDao(),
            signalRepository,
            database.governanceDao(),
        )
    }

    val issuesManifestExporter: IssuesManifestExporter by lazy {
        val producerVersion = appContext.packageManager
            .getPackageInfo(appContext.packageName, 0)
            .versionName ?: "0.0.0"
        IssuesManifestExporter(
            contentResolver = appContext.contentResolver,
            producerVersion = producerVersion,
        )
    }

    companion object { const val AI_KEY = "ai_api_key" }
}
