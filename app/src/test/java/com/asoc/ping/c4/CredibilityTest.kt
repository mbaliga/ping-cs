package com.asoc.ping.c4

import com.asoc.ping.data.db.entities.QuotaEntity
import com.asoc.ping.data.macros.Macro
import com.asoc.ping.data.macros.Macros
import com.asoc.ping.data.macros.Release
import com.asoc.ping.data.macros.ReleaseClose
import com.asoc.ping.data.notify.SpikeDetector
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.data.play.PlayReviewsApiClient
import com.asoc.ping.data.play.QuotaGuard
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.domain.repository.SignalRepository
import com.asoc.ping.fakes.FakeSignalDao
import com.asoc.ping.play.FakeCheckpointDao
import com.asoc.ping.play.FakeGovernanceDao
import com.asoc.ping.play.FakePlayAuth
import com.asoc.ping.play.MemCreds
import com.asoc.ping.ui.rooms.InboxModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CredibilityTest {
    private fun sig(key: String, inc: String?, author: String? = null, type: SignalType = SignalType.PLAY_REVIEW, state: ReplyState = ReplyState.NONE, at: Long = 10, rating: Int? = null, meta: String? = null, project: String = "fotoz") =
        Signal(sourceKey = key, type = type, title = "t", body = "b", authorName = author, rating = rating, createdAt = at, sourceUpdatedAt = at, ingestedAt = at, incidentId = inc, replyState = state, projectId = project, metadataJson = meta)

    // ---- macros
    @Test fun `macros fill what they know and flag the rest, never guessing`() {
        val r = Macros.resolve("Hi {name}, fixed in {app} {version}: {changelog}", mapOf("{name}" to "Ann", "{app}" to "Fotoz", "{version}" to null, "{changelog}" to ""))
        assertEquals("Hi Ann, fixed in Fotoz {version}: {changelog}", r.text)
        assertEquals(listOf("{version}", "{changelog}"), r.unresolved)
        assertEquals(emptyList<String>(), Macros.resolve("Thanks!", emptyMap()).unresolved)
    }

    @Test fun `variables come from the signal, the app and the newest release`() {
        val rel = Release("1.2.1", "Export works again", 5)
        assertEquals("Ann", Macros.varsFor(sig("k", "i", author = "Ann Lee"), "Fotoz", rel)["{name}"])
        assertEquals("Ann", Macros.varsFor(sig("k", "i", author = "Ann <ann@x.org>"), "Fotoz", rel)["{name}"])
        assertNull(Macros.varsFor(sig("k", "i", author = "ann@x.org"), "Fotoz", rel)["{name}"])
        assertEquals("1.2.1", Macros.varsFor(sig("k", "i"), "Fotoz", rel)["{version}"])
        assertEquals("1.1.0", Macros.varsFor(sig("k", "i", meta = """{"appVersionName":"1.1.0"}"""), "Fotoz", null)["{version}"])
        assertEquals("Export works again", Macros.varsFor(sig("k", "i"), "Fotoz", rel)["{changelog}"])
    }

    @Test fun `stored macros, releases and snoozes round-trip, and bad data falls back`() {
        val m = listOf(Macro("A", "a {name}"))
        assertEquals(m, Macros.decodeMacros(Macros.encodeMacros(m)))
        val r = mapOf("fotoz" to listOf(Release("1.0", "n", 1)))
        assertEquals(r, Macros.decodeReleases(Macros.encodeReleases(r)))
        assertEquals(mapOf("inc" to 5L), Macros.decodeSnoozes(Macros.encodeSnoozes(mapOf("inc" to 5L))))
        assertEquals(emptyList<Macro>(), Macros.decodeMacros("not json"))
        assertTrue(Macros.STARTERS.any { it.body.contains("{changelog}") })
    }

    // ---- release close
    @Test fun `closing with a release resolves only live incidents and drafts only unanswered answerable signals`() {
        fun inc(id: String, st: IncidentStatus) = Incident(id, id, "", Severity.MEDIUM, st, false, createdAt = 1, updatedAt = 1)
        val incidents = listOf(inc("a", IncidentStatus.OPEN), inc("b", IncidentStatus.ACKNOWLEDGED), inc("c", IncidentStatus.RESOLVED))
        val signals = listOf(
            sig("play:x:1", "a", author = "Ann"), sig("play:x:2", "a", state = ReplyState.SENT),
            sig("manual:1", "a", type = SignalType.MANUAL), sig("github:o/r#4", "b", type = SignalType.GITHUB_ISSUE), sig("play:x:9", "c"),
        )
        val plan = ReleaseClose.plan(incidents, signals, Release("1.2.1", "Export fixed", 1), "Hi {name}, fixed in {version}: {changelog}", "Fotoz")
        assertEquals(listOf("a", "b"), plan.resolve.map { it.id })
        assertEquals(listOf("play:x:1", "github:o/r#4"), plan.drafts.map { it.first.sourceKey })
        assertEquals("Hi Ann, fixed in 1.2.1: Export fixed", plan.drafts[0].second.text)
        assertEquals(listOf("{name}"), plan.drafts[1].second.unresolved) // no author: flagged, not guessed
    }

    // ---- spike alert
    @Test fun `a spike alerts once when enough low ratings land inside the window`() {
        val day = 24 * 3_600_000L
        val now = 10 * day
        val projects = listOf(Project("fotoz", "Fotoz", "x", 1))
        val lows = (1..5).map { sig("play:x:$it", "a", rating = it % 2 + 1, at = now - 3_600_000L * it) }
        val alert = SpikeDetector.plan(projects, lows, now, since = 0, threshold = 5, windowHours = 24).single()
        assertEquals("▼ 5 low ratings for Fotoz", alert.title)
        assertEquals("5 low ratings", alert.publicText)
        assertTrue(SpikeDetector.plan(projects, lows, now, since = now, threshold = 5, windowHours = 24).isEmpty()) // already alerted
        assertTrue(SpikeDetector.plan(projects, lows.drop(1), now, 0, 5, 24).isEmpty())                     // below threshold
        assertTrue(SpikeDetector.plan(projects, lows, now, 0, 5, 1).isEmpty())                                // outside window
        assertTrue(SpikeDetector.plan(projects, lows, now, 0, 0, 24).isEmpty())                               // off
    }

    // ---- snooze
    @Test fun `a snoozed incident leaves the inbox until its time and then comes back`() {
        val incident = Incident("a", "Crash", "", Severity.HIGH, IncidentStatus.OPEN, false, createdAt = 1, updatedAt = 1, projectId = "fotoz")
        val signals = listOf(sig("play:x:1", "a", at = 1_000))
        val projects = listOf(Project("fotoz", "Fotoz", "x", 1))
        val snoozed = InboxModel.build(projects, listOf(incident), signals, emptyList(), now = 2_000, snoozedUntil = mapOf("a" to 5_000))
        assertTrue(snoozed.open.isEmpty() && snoozed.quiet.isEmpty()); assertEquals(1, snoozed.snoozed)
        val back = InboxModel.build(projects, listOf(incident), signals, emptyList(), now = 6_000, snoozedUntil = mapOf("a" to 5_000))
        assertEquals(1, back.open.size); assertEquals(0, back.snoozed)
    }

    // ---- quota
    @Test fun `remaining Play replies is a read-only count with the reset time`() = runTest {
        val gov = FakeGovernanceDao()
        val q = QuotaGuard(gov, now = { 10_000 }, postsPerDay = 1500)
        assertEquals(1500 to null, q.remainingPosts("com.x"))
        gov.upsertQuota(QuotaEntity("post:com.x", 4_000, 1490))
        assertEquals(10 to (4_000 + 24 * 3_600_000L), q.remainingPosts("com.x"))
        assertEquals(1490, gov.findQuota("post:com.x")!!.count) // reading did not count
    }

    // ---- translation
    @Test fun `Play translation is requested, the original stays the body, the translation sits beside it`() = runTest {
        val server = MockWebServer().also { it.start() }
        val creds = MemCreds().apply { putPlayServiceAccountKeyJson("""{"client_email":"sa@x","private_key":"pem"}""") }
        val signals = SignalRepository(FakeSignalDao())
        val api = PlayReviewsApiClient(OkHttpClient(), FakePlayAuth(), server.url("/").toString().trimEnd('/'), translationLanguage = { "en" })
        val repo = PlayReviewRepository(api, FakePlayAuth(), creds, FakeCheckpointDao(), signals, FakeGovernanceDao(), io = Dispatchers.Unconfined)
        server.enqueue(MockResponse().setBody("""{"reviews":[{"reviewId":"r1","authorName":"A","comments":[{"userComment":{"text":"It crashes on start","originalText":"Es stürzt beim Start ab","reviewerLanguage":"de","starRating":1,"lastModified":{"seconds":"1700000000"}}}]}]}"""))
        repo.pollRecentReviews("com.x", "fotoz")
        assertTrue(server.takeRequest().path!!.contains("translationLanguage=en"))
        val s = signals.observeAll().first().single()
        assertEquals("Es stürzt beim Start ab", s.body)
        assertEquals("It crashes on start", Json.parseToJsonElement(s.metadataJson!!).jsonObject["translation"]!!.jsonPrimitive.content)
        server.shutdown()
    }
}
