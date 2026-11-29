package com.asoc.ping.outbound

import com.asoc.ping.data.github.GitHubReplyRepository
import com.asoc.ping.data.github.GitHubWriteClient
import com.asoc.ping.data.github.GithubIssueRef
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.data.play.PlayReviewsApiClient
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.domain.repository.SignalRepository
import com.asoc.ping.fakes.FakeSignalDao
import com.asoc.ping.play.FakeCheckpointDao
import com.asoc.ping.play.FakeGovernanceDao
import com.asoc.ping.play.FakePlayAuth
import com.asoc.ping.play.MemCreds
import com.asoc.ping.ui.reply.ConfirmGate
import com.asoc.ping.ui.reply.GithubComment
import com.asoc.ping.ui.reply.GithubIssue
import com.asoc.ping.ui.reply.ReplySender
import com.asoc.ping.ui.reply.SendOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Nothing is dispatched without the confirm step, what is sent is exactly what was shown, and nothing retries. */
class ReplySenderTest {
    private lateinit var server: MockWebServer
    private lateinit var signals: SignalRepository
    private lateinit var gov: FakeGovernanceDao
    private lateinit var sender: ReplySender
    private val key = "github:me/app#12"
    private val ref = GithubIssueRef.parse(key)!!

    @Before fun setUp() = runTest {
        server = MockWebServer().also { it.start() }
        gov = FakeGovernanceDao()
        signals = SignalRepository(FakeSignalDao())
        val base = server.url("/").toString().trimEnd('/')
        val creds = MemCreds().apply { putGithubToken("tok") }
        val gh = GitHubReplyRepository(GitHubWriteClient(OkHttpClient(), { creds.getGithubToken() }, base), signals, gov, io = Dispatchers.Unconfined)
        val play = PlayReviewRepository(PlayReviewsApiClient(OkHttpClient(), FakePlayAuth(), base), FakePlayAuth(), creds, FakeCheckpointDao(), signals, gov, io = Dispatchers.Unconfined)
        sender = ReplySender(play, gh)
        signals.ingestOrUpdate(Signal(sourceKey = key, type = SignalType.GITHUB_ISSUE, title = "Crash", body = "it crashes", authorName = "u", rating = null, createdAt = 1, sourceUpdatedAt = 1, ingestedAt = 1))
    }

    @After fun tearDown() = server.shutdown()

    private suspend fun replyState() = signals.observeAll().first().single { it.sourceKey == key }.replyState

    @Test fun `requesting a send dispatches nothing`() = runTest {
        sender.request(GithubComment(ref, key, "Fixed in 1.2", true))
        sender.request(GithubIssue("inc_1", "me", "app", "T", "B", true))
        assertEquals(0, server.requestCount)
        assertEquals(0, gov.logs.size)
    }

    @Test fun `confirming without a request dispatches nothing`() = runTest {
        assertNull(sender.confirmAndSend())
        assertEquals(0, server.requestCount)
    }

    @Test fun `confirm sends exactly the shown text once, logs one row, and a second confirm sends nothing`() = runTest {
        sender.request(GithubComment(ref, key, "Fixed in 1.2", true))
        val shown = sender.pending.value!!.exactText
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"html_url":"https://github.com/me/app/issues/12#issuecomment-9"}"""))

        val r = sender.confirmAndSend() as SendOutcome.Sent
        assertEquals("https://github.com/me/app/issues/12#issuecomment-9", r.url)
        assertEquals(1, server.requestCount)
        assertTrue(server.takeRequest().body.readUtf8().contains(shown))
        assertEquals(ReplyState.SENT, replyState())
        assertEquals(listOf("SENT"), gov.logs.map { it.outcome })
        assertEquals("Fixed in 1.2", gov.logs.single().textSent)

        assertNull(sender.confirmAndSend())
        assertEquals(1, server.requestCount)
        assertEquals(1, gov.logs.size)
    }

    @Test fun `a failure needs attention and is never retried without a new request and confirm`() = runTest {
        sender.request(GithubComment(ref, key, "Fixed in 1.2", true))
        server.enqueue(MockResponse().setResponseCode(403))
        val r = sender.confirmAndSend() as SendOutcome.Failed
        assertTrue(r.message, r.message.contains("Issues: Read and write"))
        assertEquals(ReplyState.FAILED, replyState())
        assertEquals(listOf("FAILED"), gov.logs.map { it.outcome })
        assertEquals(403, gov.logs.single().httpStatus)

        assertNull(sender.confirmAndSend()) // no automatic retry
        assertEquals(1, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"html_url":"u"}"""))
        sender.request(GithubComment(ref, key, "Fixed in 1.2", true)) // a fresh request + confirm is allowed
        assertTrue(sender.confirmAndSend() is SendOutcome.Sent)
        assertEquals(listOf("FAILED", "SENT"), gov.logs.map { it.outcome }) // append-only
    }

    @Test fun `cancel discards the pending action`() = runTest {
        sender.request(GithubComment(ref, key, "x", true))
        sender.cancel()
        assertNull(sender.confirmAndSend())
        assertEquals(0, server.requestCount)
    }

    @Test fun `creating an issue posts the confirmed title and body once and logs it against the incident`() = runTest {
        sender.request(GithubIssue("inc_1", "me", "app", "Crash on start", "Details", false))
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"html_url":"https://github.com/me/app/issues/40","number":40}"""))
        val r = sender.confirmAndSend() as SendOutcome.Sent
        assertEquals("https://github.com/me/app/issues/40", r.url)
        val req = server.takeRequest()
        assertEquals("/repos/me/app/issues", req.path)
        assertTrue(req.body.readUtf8().let { it.contains("Crash on start") && it.contains("Details") })
        val row = gov.logs.single()
        assertEquals("incident:inc_1", row.signalSourceKey)
        assertEquals("https://github.com/me/app/issues/40", row.destination)
    }

    @Test fun `the gate runs the captured action even if the world changes after request`() = runTest {
        val gate = ConfirmGate<String>()
        gate.request("exact text")
        val ran = mutableListOf<String>()
        gate.confirm { ran += it }
        gate.confirm { ran += it }
        assertEquals(listOf("exact text"), ran)
    }
}
