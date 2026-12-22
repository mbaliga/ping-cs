package com.asoc.ping.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.asoc.ping.data.db.entities.MailboxEntity
import com.asoc.ping.data.db.entities.SourceHealthEntity
import com.asoc.ping.data.db.entities.SuggestionEntity
import com.asoc.ping.data.macros.ClosePlan
import com.asoc.ping.data.macros.Macro
import com.asoc.ping.data.macros.Macros
import com.asoc.ping.data.macros.Release
import com.asoc.ping.data.mail.MailboxKind
import com.asoc.ping.domain.ai.ProviderPreset
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ProjectSource
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.ui.guidance.Guidance
import com.asoc.ping.ui.incident.IncidentDetailScreen
import com.asoc.ping.ui.incident.IncidentDetailUiState
import com.asoc.ping.ui.incident.ThreadActions
import com.asoc.ping.ui.projects.ProjectDetailActions
import com.asoc.ping.ui.projects.ProjectDetailScreen
import com.asoc.ping.ui.settings.SettingsActions
import com.asoc.ping.ui.settings.SettingsRoom
import com.asoc.ping.ui.settings.SettingsUiState
import com.asoc.ping.ui.theme.CsAppTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for the three screens that read a view model directly: Settings, the incident Thread and
 * Project detail. Each renders through its actions interface with a fake holding fixed state.
 * A tall screen (h1600dp) so a golden shows most of each scrolling screen, not just its top.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w393dp-h1600dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class DetailScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val day = 24L * 3600 * 1000
    private val now = 1_764_000_000_000L
    private val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    @Before fun pin() { TimeZone.setDefault(TimeZone.getTimeZone("UTC")); Locale.setDefault(Locale.US) }

    private fun shot(name: String, dark: Boolean, scale: Float = 1f, content: @Composable () -> Unit) {
        rule.setContent {
            CsAppTheme(useDarkTheme = dark) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) { content() } }
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options)
    }

    // ---- fixtures

    private val fotoz = Project("fotoz", "Fotoz", "github:me/fotoz", 1)
    private fun sig(key: String, type: SignalType, title: String, body: String, at: Long, state: ReplyState = ReplyState.NONE, rating: Int? = null, author: String? = null, meta: String? = null) =
        Signal(sourceKey = key, type = type, title = title, body = body, authorName = author, rating = rating, createdAt = at, sourceUpdatedAt = at, ingestedAt = at,
            incidentId = "a", replyState = state, projectId = "fotoz", metadataJson = meta)
    private val crash = Incident("a", "Crash on start after 1.2 update", "Several users report the app closing on launch since 1.2.", Severity.HIGH, IncidentStatus.OPEN, false,
        createdAt = now - 4 * day, updatedAt = now - 3600_000, projectId = "fotoz")
    private val other = Incident("b", "Export button does nothing", "", Severity.MEDIUM, IncidentStatus.OPEN, false, createdAt = now - 5 * day, updatedAt = now - day, projectId = "fotoz")

    // ---- Settings

    private class FakeSettings(ui: SettingsUiState, boxes: List<MailboxEntity>, health: List<SourceHealthEntity>) : SettingsActions {
        override val uiState: StateFlow<SettingsUiState> = MutableStateFlow(ui)
        override val mailboxes: StateFlow<List<MailboxEntity>> = MutableStateFlow(boxes)
        override val sourceHealth: StateFlow<List<SourceHealthEntity>> = MutableStateFlow(health)
        override val haptics: StateFlow<Boolean> = MutableStateFlow(true)
        override val macros: StateFlow<List<Macro>> = MutableStateFlow(Macros.STARTERS)
        override val tone: StateFlow<String> = MutableStateFlow("Warm, brief, no exclamation marks")
        override fun saveGithubToken(t: String) {}
        override fun savePlayKey(json: String) {}
        override fun clearCredentials() {}
        override fun setNotifyNew(on: Boolean) {}
        override fun setSpike(threshold: Int, windowHours: Int) {}
        override fun setGuidance(g: Guidance) {}
        override fun setHaptics(on: Boolean) {}
        override fun saveMacro(name: String, body: String) {}
        override fun deleteMacro(name: String) {}
        override fun setTone(line: String) {}
        override fun setInterval(minutes: Int) {}
        override fun addMailbox(label: String, kind: MailboxKind, host: String, port: Int, user: String, folder: String, secret: String) {}
        override fun setMailboxEnabled(m: MailboxEntity, on: Boolean) {}
        override fun deleteMailbox(m: MailboxEntity) {}
        override fun hasMailSecret(m: MailboxEntity) = true
        override fun beginGmailAuth(m: MailboxEntity) = ""
        override fun shareDiagnostics(context: Context) {}
        override fun saveAi(preset: ProviderPreset?, baseUrl: String, model: String, key: String) {}
        override fun clearAiKey() {}
        override fun testAi() {}
    }

    private val settings get() = FakeSettings(
        SettingsUiState(hasGithubToken = true, aiPreset = ProviderPreset.ASOM, intervalMinutes = 30, notifyNew = true),
        listOf(MailboxEntity("m1", "Support", MailboxKind.IMAP.name, "imap.example.com", 993, "support@example.com", "INBOX", true)),
        listOf(
            SourceHealthEntity("github:me/fotoz", now - 600_000, null, null),
            SourceHealthEntity("play:com.example.notes", null, now, "Google Play refused the service account. Check it is invited in Play Console with access to reviews."),
        ),
    )

    @Test fun settings_dark() = shot("settings_dark", true) { SettingsRoom(settings, Modifier, clock = { now }) }
    @Test fun settings_light() = shot("settings_light", false) { SettingsRoom(settings, Modifier, clock = { now }) }
    @Test fun settings_dark_200() = shot("settings_dark_200", true, 2f) { SettingsRoom(settings, Modifier, clock = { now }) }

    // ---- Thread

    private class FakeThread(state: IncidentDetailUiState) : ThreadActions {
        override val uiState: StateFlow<IncidentDetailUiState> = MutableStateFlow(state)
        override fun setSeverity(severity: Severity) {}
        override fun setStatus(status: IncidentStatus) {}
        override fun markRecurringOf(otherId: String) {}
        override fun mergeWith(otherId: String) {}
        override fun toggleSplit(sourceKey: String) {}
        override fun splitOut(onDone: (String?) -> Unit) {}
        override fun runTriage() {}
        override fun runMergeSuggestions() {}
        override fun accept(id: String) {}
        override fun reject(id: String) {}
        override fun consumeMessage() {}
        override fun setKind(kind: com.asoc.ping.data.plan.FeedbackKind?) {}
        override fun setSlot(slot: com.asoc.ping.data.plan.PlanSlot?) {}
        override fun linkIssue(ref: String) {}
        override fun unlinkIssue() {}
        override fun refreshIssue() {}
    }

    private val thread get() = FakeThread(
        IncidentDetailUiState(
            incident = crash,
            signals = listOf(
                sig("play:com.example.fotoz:r1", SignalType.PLAY_REVIEW, "1★ review", "Crashes every time I open it since the update.", now - 2 * day, rating = 1, author = "Ann Lee",
                    meta = """{"device":"RedMagic 11 Pro","appVersionName":"1.2.0","lang":"en"}"""),
                sig("github:me/fotoz#12", SignalType.GITHUB_ISSUE, "Crash: NullPointerException in Keymap.load", "Stack trace attached.", now - day, state = ReplyState.SENT),
                sig("play:com.example.fotoz:r2", SignalType.PLAY_REVIEW, "2★ review", "Still broken on Pixel 9.", now - 3600_000, state = ReplyState.FAILED, rating = 2, author = "Bo"),
            ),
            others = listOf(other),
            suggestions = listOf(SuggestionEntity("s1", "INCIDENT", "a", "TRIAGE",
                """{"severity":"CRITICAL","title":"Crash on launch in 1.2","summary":"Null keymap on first start.","reasons":["3 reports in 2 days","same stack frame"]}""",
                "LOCAL", "gemma4-e2b", "triage.v1", now - 1800_000, "PENDING")),
            aiConfigured = true, isLoading = false, projectName = "Fotoz",
            plan = com.asoc.ping.data.plan.IncidentPlan(
                kind = com.asoc.ping.data.plan.FeedbackKind.BUG, slot = com.asoc.ping.data.plan.PlanSlot.NEXT,
                issue = com.asoc.ping.data.plan.LinkedIssue("me/fotoz", 14, "https://github.com/me/fotoz/issues/14", "closed", now - 600_000),
            ),
            nextVersion = "1.3.0", defaultRepo = "me/fotoz",
        ),
    )

    @Composable private fun threadScreen() = IncidentDetailScreen(thread, onBack = {}, onOpenReply = {}, onOpenIncident = {})
    @Test fun thread_dark() = shot("thread_dark", true) { threadScreen() }
    @Test fun thread_light() = shot("thread_light", false) { threadScreen() }
    @Test fun thread_dark_200() = shot("thread_dark_200", true, 2f) { threadScreen() }

    // ---- Project detail

    private inner class FakeProject : ProjectDetailActions {
        override val project: StateFlow<Project?> = MutableStateFlow(fotoz)
        override val sources: StateFlow<List<ProjectSource>> = MutableStateFlow(listOf(
            ProjectSource(1, "fotoz", SourceKind.GITHUB_REPO, "me/fotoz"), ProjectSource(2, "fotoz", SourceKind.PLAY_PACKAGE, "com.example.fotoz"),
            ProjectSource(3, "fotoz", SourceKind.MAILBOX_FILTER, "subject contains \"[Fotoz]\""),
        ))
        override val status: StateFlow<String?> = MutableStateFlow(null)
        override val releases: StateFlow<List<Release>> = MutableStateFlow(listOf(Release("1.2.1", "Export works again; no more crash on start.", now - day)))
        override val openIncidents: StateFlow<List<Incident>> = MutableStateFlow(listOf(crash, other))
        override val macros: StateFlow<List<Macro>> = MutableStateFlow(Macros.STARTERS)
        override val quota: StateFlow<Map<String, Pair<Int, Long?>>> = MutableStateFlow(mapOf("com.example.fotoz" to (1488 to now + 3 * 3600_000L)))
        private val dark = Incident("c", "Dark mode text unreadable", "", Severity.LOW, IncidentStatus.OPEN, false, createdAt = now - 6 * day, updatedAt = now - 2 * day, projectId = "fotoz")
        override val plan: StateFlow<com.asoc.ping.data.plan.ProjectPlan?> = MutableStateFlow(
            com.asoc.ping.data.plan.ReleasePlanner.plan(
                "fotoz", listOf(crash, other, dark),
                mapOf(
                    "a" to listOf(
                        sig("play:r1", SignalType.PLAY_REVIEW, "1★", "Crashes", now - day, rating = 1),
                        sig("play:r2", SignalType.PLAY_REVIEW, "2★", "Still broken", now - day, rating = 2),
                        sig("mail:1", SignalType.EMAIL, "Crash report", "", now - day, meta = """{"reportAnchor":"crash|fotoz|NPE|Keymap.load"}"""),
                    ),
                    "b" to listOf(sig("mail:2", SignalType.EMAIL, "Export", "", now - day)),
                    "c" to listOf(sig("play:r3", SignalType.PLAY_REVIEW, "3★", "Hard to read", now - day, rating = 3)),
                ),
                com.asoc.ping.data.plan.PlanState(
                    incidents = mapOf(
                        "a" to com.asoc.ping.data.plan.IncidentPlan(kind = com.asoc.ping.data.plan.FeedbackKind.BUG, slot = com.asoc.ping.data.plan.PlanSlot.NEXT,
                            issue = com.asoc.ping.data.plan.LinkedIssue("me/fotoz", 14, "https://github.com/me/fotoz/issues/14", "open", now)),
                        "c" to com.asoc.ping.data.plan.IncidentPlan(kind = com.asoc.ping.data.plan.FeedbackKind.REQUEST, slot = com.asoc.ping.data.plan.PlanSlot.LATER),
                    ),
                    next = mapOf("fotoz" to com.asoc.ping.data.plan.NextRelease("1.3.0", "Fixes the crash on start.")),
                ),
            ),
        )
        override fun setNext(version: String, notes: String) {}
        override fun setSlot(incidentId: String, slot: com.asoc.ping.data.plan.PlanSlot?) {}
        override fun shipRelease(release: Release, incidentIds: Set<String>, template: String) {}
        override fun addSource(kind: SourceKind, value: String) {}
        override fun toggle(s: ProjectSource) {}
        override fun remove(s: ProjectSource) {}
        override fun archive(onDone: () -> Unit) {}
        override fun autoTriage() = true
        override fun setAutoTriage(on: Boolean) {}
        override fun addRelease(version: String, notes: String) {}
        override fun deleteRelease(version: String) {}
        override suspend fun previewClose(release: Release, incidentIds: Set<String>, template: String) = ClosePlan(emptyList(), emptyList())
        override fun closeWithRelease(release: Release, incidentIds: Set<String>, template: String) {}
        override fun refreshQuota() {}
        override fun backfill(context: Context, uri: Uri, month: String) {}
        override fun exportTo(uri: Uri) {}
        override fun share(context: Context) {}
        override fun syncNow() {}
    }

    @Test fun project_detail_dark() = shot("project_detail_dark", true) { ProjectDetailScreen(FakeProject(), onBack = {}, initialMonth = "2025-11") }
    @Test fun project_detail_light() = shot("project_detail_light", false) { ProjectDetailScreen(FakeProject(), onBack = {}, initialMonth = "2025-11") }
    @Test fun project_detail_dark_200() = shot("project_detail_dark_200", true, 2f) { ProjectDetailScreen(FakeProject(), onBack = {}, initialMonth = "2025-11") }
}
