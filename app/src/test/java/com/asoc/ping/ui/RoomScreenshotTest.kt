package com.asoc.ping.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.asoc.ping.data.db.entities.ReplyLogEntity
import com.asoc.ping.data.db.entities.SourceHealthEntity
import com.asoc.ping.data.db.entities.SuggestionEntity
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ProjectSource
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.ui.components.ReviewSheet
import com.asoc.ping.ui.dashboard.HomeState
import com.asoc.ping.ui.rooms.Compass
import com.asoc.ping.ui.rooms.InboxContent
import com.asoc.ping.ui.rooms.InboxModel
import com.asoc.ping.ui.rooms.IncidentsActions
import com.asoc.ping.ui.rooms.IncidentsContent
import com.asoc.ping.ui.rooms.ProjectRows
import com.asoc.ping.ui.rooms.ProjectsContent
import com.asoc.ping.ui.rooms.PulseContent
import com.asoc.ping.ui.rooms.PulseModel
import com.asoc.ping.ui.rooms.RepliesContent
import com.asoc.ping.ui.rooms.RepliesModel
import com.asoc.ping.ui.rooms.Room
import com.asoc.ping.ui.theme.CsAppTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.util.Locale
import java.util.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Roborazzi goldens for the rooms, light and dark and at 200 % font (04-ROOMS-UX §8). Fixed data,
 * clock, zone and locale, so a diff is a real visual change. Re-record with `./gradlew recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalRoborazziApi::class)
class RoomScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val day = 24L * 3600 * 1000
    private val now = 1_764_000_000_000L
    private val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    @Before fun pin() { TimeZone.setDefault(TimeZone.getTimeZone("UTC")); Locale.setDefault(Locale.US) }

    private val projects = listOf(Project("fotoz", "Fotoz", "github:me/fotoz", 1), Project("notes", "Notes", "csapp:notes", 2), Project("inbox", "Inbox", "csapp:inbox", 0))
    private fun sig(key: String, type: SignalType, inc: String?, at: Long, title: String, state: ReplyState = ReplyState.NONE, project: String = "fotoz", rating: Int? = null, draft: String? = null) =
        Signal(sourceKey = key, type = type, title = title, body = "", authorName = null, rating = rating, createdAt = at, sourceUpdatedAt = at, ingestedAt = at, incidentId = inc, replyState = state, projectId = project, replyDraft = draft)
    private fun inc(id: String, title: String, sev: Severity = Severity.MEDIUM, status: IncidentStatus = IncidentStatus.OPEN, project: String = "fotoz") =
        Incident(id, title, "", sev, status, false, createdAt = now - 5 * day, updatedAt = now - day, projectId = project)

    private val incidents = listOf(
        inc("a", "Crash on start after 1.2 update", Severity.HIGH), inc("b", "Export button does nothing"), inc("c", "Dark mode text unreadable", project = "notes"),
        inc("d", "Love the new widgets", Severity.LOW, IncidentStatus.ACKNOWLEDGED),
    )
    private val signals = listOf(
        sig("play:fotoz:1", SignalType.PLAY_REVIEW, "a", now - 3600_000, "1★ crashes every time", rating = 1),
        sig("github:me/fotoz#12", SignalType.GITHUB_ISSUE, "a", now - 2 * 3600_000, "Crash: NullPointerException in Keymap.load"),
        sig("mail:m1:x", SignalType.EMAIL, "b", now - day, "Export not working", state = ReplyState.DRAFTED, draft = "Thanks — fixed in 1.2.1, out this week."),
        sig("play:notes:2", SignalType.PLAY_REVIEW, "c", now - 2 * day, "2★ can't read anything", project = "notes", rating = 2),
        sig("play:fotoz:3", SignalType.PLAY_REVIEW, "d", now - 3 * day, "5★ widgets!", state = ReplyState.SENT, rating = 5),
        sig("play:fotoz:4", SignalType.PLAY_REVIEW, "a", now - 4 * day, "Still broken", state = ReplyState.FAILED, rating = 1),
        sig("mail:m1:y", SignalType.EMAIL, null, now - 600_000, "Question about pricing", project = "inbox"),
    )
    private val pending = listOf(SuggestionEntity("s1", "INCIDENT", "b", "TRIAGE", "{}", "LOCAL", "m", "v1", now - 1800_000, "PENDING"))
    private val log = listOf(
        ReplyLogEntity(1, "play:fotoz:3", "Thank you!", now - 2 * day, "SENT", 200, "play"),
        ReplyLogEntity(2, "play:fotoz:4", "We're on it.", now - day, "FAILED", 403, "play"),
        ReplyLogEntity(3, "incident:a", "Crash on start after 1.2 update\n\nSeverity: high", now - 3600_000, "SENT", 201, "https://github.com/me/fotoz/issues/40"),
    )
    private val sources = listOf(
        ProjectSource(1, "fotoz", SourceKind.GITHUB_REPO, "me/fotoz"), ProjectSource(2, "fotoz", SourceKind.PLAY_PACKAGE, "com.example.fotoz"),
        ProjectSource(3, "notes", SourceKind.PLAY_PACKAGE, "com.example.notes"), ProjectSource(4, "notes", SourceKind.MAILBOX_FILTER, "subject contains \"[Notes]\""),
    )
    private val health = listOf(SourceHealthEntity("github:me/fotoz", now - 600_000, null, null),
        SourceHealthEntity("play:com.example.notes", null, now, "Google Play refused the service account. Check it is invited in Play Console with access to reviews."))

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

    private fun variants(base: String, content: @Composable () -> Unit) {
        shot("${base}_dark", dark = true, content = content)
    }

    @Composable private fun inbox() = InboxContent(InboxModel.build(projects, incidents, signals, pending, now), false, now, Modifier, {}, {}, {}, {}, {}, {})
    @Composable private fun replies(tab: Int) = RepliesContent(RepliesModel.build(signals, log), Modifier, {}, {}, initialTab = tab)
    @Composable private fun projectsRoom() = ProjectsContent(ProjectRows.build(projects, sources, health, signals), Modifier, {}, {})
    @Composable private fun pulse() = PulseContent(PulseModel.build(projects, incidents, signals, now), {}, {})
    @Composable private fun incidentsRoom() = IncidentsContent(
        HomeState(projects = projects, selected = projects[0], incidents = incidents.filter { it.projectId == "fotoz" },
            severityCounts = mapOf(Severity.HIGH to 1, Severity.MEDIUM to 1, Severity.LOW to 1)),
        IncidentsActions.None, Modifier, {}, {},
    )

    @Test fun inbox_dark() = shot("inbox_dark", true) { inbox() }
    @Test fun inbox_light() = shot("inbox_light", false) { inbox() }
    @Test fun inbox_dark_200() = shot("inbox_dark_200", true, 2f) { inbox() }
    @Test fun incidents_dark() = shot("incidents_dark", true) { incidentsRoom() }
    @Test fun incidents_light() = shot("incidents_light", false) { incidentsRoom() }
    @Test fun incidents_dark_200() = shot("incidents_dark_200", true, 2f) { incidentsRoom() }
    @Test fun projects_dark() = shot("projects_dark", true) { projectsRoom() }
    @Test fun projects_light() = shot("projects_light", false) { projectsRoom() }
    @Test fun projects_dark_200() = shot("projects_dark_200", true, 2f) { projectsRoom() }
    @Test fun replies_sent_dark() = shot("replies_sent_dark", true) { replies(1) }
    @Test fun replies_failed_light() = shot("replies_failed_light", false) { replies(2) }
    @Test fun replies_drafts_dark_200() = shot("replies_drafts_dark_200", true, 2f) { replies(0) }
    @Test fun pulse_dark() = shot("pulse_dark", true) { pulse() }
    @Test fun pulse_light() = shot("pulse_light", false) { pulse() }
    @Test fun pulse_dark_200() = shot("pulse_dark_200", true, 2f) { pulse() }
    @Test fun compass_dark() = shot("compass_dark", true) { Compass(Room.PROJECTS) {} }
    @Test fun compass_light_200() = shot("compass_light_200", false, 2f) { Compass(Room.REPLIES) {} }

    @Test fun models_light_200() = shot("models_light_200", false, 2f) { modelsContent() }
    @Test fun models_dark() = shot("models_dark", true) { modelsContent() }

    @Composable private fun modelsContent() {
        val cat = com.asoc.ping.data.ai.ModelCatalogue.parse(java.io.File("src/main/assets/models/catalogue.v1.json").readText())
        com.asoc.ping.ui.models.ModelsContent(
            com.asoc.ping.ui.models.ModelsUi(catalogue = cat, deviceRamMb = 12_288, asom = com.asoc.ping.data.ai.AsomStatus.Ready(listOf("gemma4-e2b", "qwen3.5-2b")),
                activePreset = com.asoc.ping.domain.ai.ProviderPreset.ASOM, activeModel = "gemma4-e2b"),
            {}, {}, {},
        ) { androidx.compose.material3.Text("(cloud providers)") }
    }

    @Test fun review_sheet_dark() {
        rule.setContent {
            CsAppTheme(useDarkTheme = true) {
                // The screen the sheet rises over, as in the app (the lens is glass: it shows its ground).
                androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                    androidx.compose.material3.Text("Reply to Ann Lee", androidx.compose.ui.Modifier.padding(16.dp), style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                }
                ReviewSheet(
                    title = "Review & send", destination = "Google Play review reply", exactText = "Thanks — fixed in 1.2.1, out this week.",
                    counter = "40/350 characters", visibility = "⚠ This will be public: it is posted under your developer name on Google Play.",
                    firstTime = true, confirmLabel = "Hold to send to Google Play", effect = "Send reply to Google Play", onConfirm = {}, onCancel = {},
                )
            }
        }
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/review_sheet_dark.png", roborazziOptions = options)
    }
}
