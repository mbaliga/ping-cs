package com.asoc.ping.firstrun

import com.asoc.ping.data.github.GitHubRepoClient
import com.asoc.ping.data.mail.MailboxKind
import com.asoc.ping.data.project.ProjectRepository
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.mail.FakeProjectDao
import com.asoc.ping.play.MemCreds
import com.asoc.ping.ui.firstrun.FirstRunController
import com.asoc.ping.ui.firstrun.FirstRunPolicy
import com.asoc.ping.ui.nav.Destinations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FirstRunTest {
    private lateinit var server: MockWebServer
    private val dao = FakeProjectDao()
    private val creds = MemCreds()
    private lateinit var controller: FirstRunController

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val client = GitHubRepoClient(OkHttpClient(), baseUrl = server.url("/").toString().trimEnd('/'))
        controller = FirstRunController(ProjectRepository(dao), dao, creds, client, Dispatchers.Unconfined)
    }

    @After fun tearDown() = server.shutdown()

    // ---- routing
    @Test fun `fresh install routes to first run`() {
        val needed = FirstRunPolicy.needed(userProjectCount = 0, mailboxCount = 0, hasGithubToken = false, dismissed = false)
        assertTrue(needed)
        assertEquals(Destinations.FIRST_RUN, FirstRunPolicy.startDestination(needed))
    }

    @Test fun `configured installs go straight to home`() {
        listOf(
            FirstRunPolicy.needed(1, 0, false, false), // has a project (e.g. migrated 1.0.0 data)
            FirstRunPolicy.needed(0, 1, false, false), // has a mailbox
            FirstRunPolicy.needed(0, 0, true, false), // has a GitHub token
            FirstRunPolicy.needed(0, 0, false, true), // skipped or finished the guide
        ).forEach {
            assertFalse(it)
            assertEquals(Destinations.HOME, FirstRunPolicy.startDestination(it))
        }
    }

    // ---- GitHub step
    @Test fun `valid token lists repos, is saved, and sends the bearer header`() = runTest {
        server.enqueue(MockResponse().setBody("""[{"full_name":"me/app","private":true,"has_issues":true},{"full_name":"me/noissues","private":false,"has_issues":false}]"""))
        val r = controller.connectGithub("  tok123 ")
        r as FirstRunController.RepoResult.Repos
        assertEquals(listOf("me/app"), r.repos.map { it.fullName })
        assertEquals("tok123", creds.getGithubToken())
        assertEquals("Bearer tok123", server.takeRequest().getHeader("Authorization"))
    }

    @Test fun `rejected token is not saved and the error is in plain words`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        val r = controller.connectGithub("bad")
        r as FirstRunController.RepoResult.Failed
        assertTrue(r.message, r.message.startsWith("GitHub rejected the token"))
        assertNull(creds.getGithubToken())
    }

    @Test fun `choosing a repo adds it as a GitHub source of the project`() = runTest {
        controller.chooseRepo("p1", "me/app")
        assertEquals(listOf(SourceKind.GITHUB_REPO.name to "me/app"), dao.sources.map { it.kind to it.value })
    }

    // ---- project + mail steps
    @Test fun `blank project name is refused and an optional package becomes a Play source`() = runTest {
        assertNull(controller.createProject("  ", ""))
        val p = controller.createProject("Fotoz", "com.example.fotoz")!!
        assertEquals("fotoz", p.id)
        assertEquals(listOf(SourceKind.PLAY_PACKAGE.name to "com.example.fotoz"), dao.sources.map { it.kind to it.value })
    }

    @Test fun `imap mailbox is stored with its secret and an optional routing filter`() = runTest {
        val id = controller.addImapMailbox("fotoz", "", "imap.example.com", 993, "me@example.com", "app-pass", "subject contains \"[Fotoz]\"")!!
        assertEquals(MailboxKind.IMAP.name, dao.boxes.single().kind)
        assertEquals("app-pass", creds.getSecret("mailbox_$id"))
        assertEquals(SourceKind.MAILBOX_FILTER.name, dao.sources.single().kind)
        assertNull(controller.addImapMailbox("fotoz", "", "", 993, "", "x", ""))
    }
}
