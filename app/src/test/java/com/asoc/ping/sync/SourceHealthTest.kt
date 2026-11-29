package com.asoc.ping.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.asoc.ping.data.db.AppDatabase
import com.asoc.ping.data.db.entities.SourceHealthEntity
import com.asoc.ping.data.github.GitHubIssuePollRepository
import com.asoc.ping.data.github.GitHubIssuePollingClient
import com.asoc.ping.data.mail.MailPollRepository
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.data.play.PlayReviewsApiClient
import com.asoc.ping.data.play.PlayServiceAccountAuth
import com.asoc.ping.data.project.ProjectRepository
import com.asoc.ping.data.sync.HealthFormat
import com.asoc.ping.data.sync.PollCoordinator
import com.asoc.ping.data.sync.SourceHealthRecorder
import com.asoc.ping.data.sync.SourceKeys
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.domain.repository.IncidentRepository
import com.asoc.ping.domain.repository.SignalRepository
import com.asoc.ping.data.mail.ImapMailSource
import com.asoc.ping.play.MemCreds
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A failing credential must surface on that source's row, in plain words; a later success clears the error. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SourceHealthTest {
    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer
    private lateinit var coordinator: PollCoordinator
    private lateinit var projects: ProjectRepository
    private val creds = MemCreds()
    private var clock = 1_000_000L

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        server = MockWebServer().also { it.start() }
        val http = OkHttpClient()
        val signals = SignalRepository(db.signalDao())
        val gh = GitHubIssuePollingClient(http, tokenProvider = { creds.getGithubToken() }, baseUrl = server.url("/").toString().trimEnd('/'))
        val auth = PlayServiceAccountAuth(http)
        projects = ProjectRepository(db.projectDao())
        coordinator = PollCoordinator(
            projects,
            GitHubIssuePollRepository(gh, db.checkpointDao(), signals),
            PlayReviewRepository(PlayReviewsApiClient(http, auth), auth, creds, db.checkpointDao(), signals, db.governanceDao()),
            MailPollRepository(db.projectDao(), signals, creds, { ImapMailSource() }),
            IncidentRepository(db.incidentDao(), db.signalDao()),
            creds,
            SourceHealthRecorder(db.sourceHealthDao()) { clock },
        )
    }

    @After fun tearDown() { server.shutdown(); db.close() }

    @Test fun `a rejected GitHub token shows plain words on the source row, then clears after a good sync`() = runTest {
        val p = projects.create("Fotoz")
        projects.addSource(p.id, SourceKind.GITHUB_REPO, "me/app")
        val key = SourceKeys.github("me/app")

        server.enqueue(MockResponse().setResponseCode(401))
        val report = coordinator.syncAll()
        assertEquals(1, report.failures.size)
        val bad = db.sourceHealthDao().find(key)!!
        assertEquals("GitHub rejected the token. It may have expired or been revoked. Paste a new one in Settings.", bad.lastError)
        assertNull(bad.lastSuccessAt)
        val row = HealthFormat.row(bad, clock)
        assertEquals("Needs attention", row.state)
        assertEquals("⚠", row.glyph)

        clock += 60_000
        server.enqueue(MockResponse().setBody("[]"))
        coordinator.syncAll()
        val good = db.sourceHealthDao().find(key)!!
        assertNull(good.lastError)
        assertEquals(clock, good.lastSuccessAt)
        assertEquals("Working", HealthFormat.row(good, clock).state)
    }

    @Test fun `a Play source without a key reports that on its row`() = runTest {
        val p = projects.create("Fotoz")
        projects.addSource(p.id, SourceKind.PLAY_PACKAGE, "com.example.fotoz")
        coordinator.syncAll()
        val row = db.sourceHealthDao().find(SourceKeys.play("com.example.fotoz"))!!
        assertTrue(row.lastError!!.contains("service-account key"))
    }

    @Test fun `a mailbox with no saved password reports that on its row`() = runTest {
        db.projectDao().upsertMailbox(com.asoc.ping.data.db.entities.MailboxEntity("m1", "Support", "IMAP", "h", 993, "u", "INBOX", true))
        coordinator.syncAll()
        assertNotNull(db.sourceHealthDao().find(SourceKeys.mail("m1"))!!.lastError)
        assertEquals("No password saved for this mailbox. Add the app password in Settings.", db.sourceHealthDao().find(SourceKeys.mail("m1"))!!.lastError)
    }

    @Test fun `relative time reads in plain words`() {
        val e = SourceHealthEntity("github:o/r", lastSuccessAt = 0, lastErrorAt = null, lastError = null)
        assertEquals("Last success 5 min ago", HealthFormat.row(e, 5 * 60_000L).lastSuccess)
        assertEquals("Last success 2 h ago", HealthFormat.row(e, 2 * 3_600_000L).lastSuccess)
        assertEquals("Never succeeded yet", HealthFormat.row(e.copy(lastSuccessAt = null), 1).lastSuccess)
    }
}
