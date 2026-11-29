package com.asoc.ping.outbound

import com.asoc.ping.data.github.GitHubWriteClient
import com.asoc.ping.data.github.GitHubWriteException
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

class GitHubWriteClientTest {
    private lateinit var server: MockWebServer
    private var token: String? = "tok"
    private lateinit var client: GitHubWriteClient

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        client = GitHubWriteClient(OkHttpClient(), { token }, server.url("/").toString().trimEnd('/'))
    }

    @After fun tearDown() = server.shutdown()

    private fun failure(block: () -> Unit): GitHubWriteException = try { block(); throw AssertionError("expected failure") } catch (e: GitHubWriteException) { e }

    @Test fun `comment posts the body with the right path, headers and JSON`() {
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"html_url":"https://github.com/o/r/issues/7#issuecomment-1","id":1}"""))
        val posted = client.postComment("o", "r", 7, "Thanks — fixed \"soon\"")
        assertEquals("https://github.com/o/r/issues/7#issuecomment-1", posted.htmlUrl)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/repos/o/r/issues/7/comments", req.path)
        assertEquals("Bearer tok", req.getHeader("Authorization"))
        assertEquals("application/vnd.github+json", req.getHeader("Accept"))
        assertEquals("2022-11-28", req.getHeader("X-GitHub-Api-Version"))
        assertTrue(req.getHeader("Content-Type")!!.startsWith("application/json"))
        assertEquals("""{"body":"Thanks — fixed \"soon\""}""", req.body.readUtf8())
    }

    @Test fun `create issue posts title and body and returns the number`() {
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"html_url":"https://github.com/o/r/issues/9","number":9}"""))
        val posted = client.createIssue("o", "r", "Crash", "Steps\nhere")
        assertEquals(9, posted.number)
        val req = server.takeRequest()
        assertEquals("/repos/o/r/issues", req.path)
        assertEquals("""{"title":"Crash","body":"Steps\nhere"}""", req.body.readUtf8())
    }

    @Test fun `401 says the token was rejected`() {
        server.enqueue(MockResponse().setResponseCode(401))
        val e = failure { client.postComment("o", "r", 1, "x") }
        assertEquals(401, e.httpStatus)
        assertTrue(e.message!!.startsWith("GitHub rejected the token"))
    }

    @Test fun `403 without rate-limit headers says the token lacks write permission`() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"message":"Resource not accessible by personal access token"}"""))
        val e = failure { client.createIssue("o", "r", "t", "b") }
        assertEquals(403, e.httpStatus)
        assertFalse(e.rateLimited)
        assertTrue(e.message!!.contains("Issues: Read and write on o/r"))
    }

    @Test fun `403 with remaining zero is a rate limit with a retry time`() {
        server.enqueue(MockResponse().setResponseCode(403).setHeader("X-RateLimit-Remaining", "0").setHeader("X-RateLimit-Reset", "1800000000").setBody("""{"message":"API rate limit exceeded"}"""))
        val e = failure { client.postComment("o", "r", 1, "x") }
        assertTrue(e.rateLimited)
        assertTrue(e.message!!, e.message!!.startsWith("GitHub rate limit reached. Try again after"))
    }

    @Test fun `429 with Retry-After is a rate limit`() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "60"))
        val e = failure { client.postComment("o", "r", 1, "x") }
        assertTrue(e.rateLimited)
        assertEquals("GitHub rate limit reached. Try again in 60 seconds.", e.message)
    }

    @Test fun `404 says the repo or issue cannot be found`() {
        server.enqueue(MockResponse().setResponseCode(404))
        val e = failure { client.postComment("o", "r", 1, "x") }
        assertEquals(404, e.httpStatus)
        assertTrue(e.message!!.contains("cannot find o/r"))
    }

    @Test fun `422 passes GitHub's reason through and says nothing was posted`() {
        server.enqueue(MockResponse().setResponseCode(422).setBody("""{"message":"Validation Failed"}"""))
        val e = failure { client.createIssue("o", "r", "", "b") }
        assertEquals(422, e.httpStatus)
        assertEquals("GitHub refused the text: Validation Failed. Nothing was posted.", e.message)
    }

    @Test fun `a 200 is not treated as created`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        assertEquals(200, failure { client.postComment("o", "r", 1, "x") }.httpStatus)
    }

    @Test fun `no token means no request`() {
        token = null
        val e = failure { client.postComment("o", "r", 1, "x") }
        assertEquals("No GitHub token is saved. Add one in Settings.", e.message)
        assertEquals(0, server.requestCount)
    }

    @Test fun `repo visibility is read, and unknown when the lookup fails`() {
        server.enqueue(MockResponse().setBody("""{"private":false}"""))
        server.enqueue(MockResponse().setBody("""{"private":true}"""))
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(true, client.isPublic("o", "r"))
        assertEquals(false, client.isPublic("o", "r"))
        assertNull(client.isPublic("o", "r"))
    }
}
