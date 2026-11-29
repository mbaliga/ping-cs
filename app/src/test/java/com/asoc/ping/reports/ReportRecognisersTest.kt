package com.asoc.ping.reports

import com.asoc.ping.data.mail.MailMessage
import com.asoc.ping.data.mail.mailSignal
import com.asoc.ping.domain.clustering.ClusteringEngine
import com.asoc.ping.domain.reports.RecognisedReport
import com.asoc.ping.domain.reports.ReportKind
import com.asoc.ping.domain.reports.ReportRecognisers
import com.asoc.ping.domain.reports.ReportSummary
import com.asoc.ping.domain.repository.SignalRepository
import com.asoc.ping.fakes.FakeSignalDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixtures are the shared-libraries repo's own: `specs/fixtures/{crash-report-format,feedback-draft}.v1.json`
 * (the exact rendered text its tests pin) and `docs/samples/SAMPLE_REPORT_*.md` (diag/2).
 */
class ReportRecognisersTest {
    private fun res(name: String) = Thread.currentThread().contextClassLoader!!.getResourceAsStream("fixtures/reports/$name")!!.readBytes().toString(Charsets.UTF_8)
    private fun json(name: String) = Json.parseToJsonElement(res(name)).jsonObject
    private fun JsonObject.s(k: String) = this[k]!!.jsonPrimitive.content

    private val crashCases get() = json("crash-report-format.v1.json")["report"]!!.jsonArray.map { it.jsonObject }
    private val fullCrash get() = crashCases[0]["expect"]!!.jsonObject.s("rendered")
    private val feedbackCases get() = json("feedback-draft.v1.json")["render"]!!.jsonArray.map { it.jsonObject }
    private val diagSamples = listOf("audio", "ime", "service", "stream", "ui", "vision-pipeline", "wallpaper")
    private fun diag(profile: String) = res("SAMPLE_REPORT_$profile.md")

    private fun forwarded(text: String) = "---------- Forwarded message ---------\nFrom: Someone <s@example.com>\nSubject: Fwd: crash\n\n" +
        text.lines().joinToString("\n") { "> $it" } + "\n\n-- \nSent from my phone"

    // ---- crash

    @Test fun `a crash report is recognised with app, version, device and exception extracted`() {
        val r = ReportRecognisers.recognise("Crash", fullCrash)!!
        assertEquals(ReportKind.CRASH, r.kind)
        assertEquals("Example App", r.app)
        assertEquals("org.example.app", r.packageName)
        assertEquals("1.2.3 (42)", r.version)
        assertEquals("Nubia RedMagic 11 Pro, Android SDK 34", r.device)
        assertEquals("NullPointerException", r.fields["exception"])
        assertEquals("java.lang.NullPointerException", r.fields["exceptionClass"])
        assertEquals("keymap missing", r.fields["message"])
        assertEquals("GLThread 482", r.fields["thread"])
        assertEquals("example.Keymap.load", r.fields["topFrame"])
        assertEquals("crash|org.example.app|java.lang.NullPointerException|example.Keymap.load", r.anchor)
        assertFalse(r.truncated)
    }

    @Test fun `the minimal fixture report has unknown fields, no anchor, and is marked cut short`() {
        val r = ReportRecognisers.recognise("", crashCases[1]["expect"]!!.jsonObject.s("rendered"))!!
        assertEquals(ReportKind.CRASH, r.kind)
        assertEquals("Example Minimal", r.app)
        assertNull(r.version)
        assertNull(r.packageName)
        assertNull(r.anchor)
        assertTrue(r.truncated)
    }

    @Test fun `a truncated crash keeps what is readable and the top frame survives a cut inside the trace`() {
        val cutInTrace = fullCrash.substringBefore("\tat example.Main.main")
        val r = ReportRecognisers.recognise("", cutInTrace)!!
        assertEquals("example.Keymap.load", r.fields["topFrame"])
        assertEquals(ReportRecognisers.recognise("", fullCrash)!!.anchor, r.anchor)

        val cutBeforeTrace = fullCrash.substringBefore("java.lang.NullPointerException: keymap missing\n\tat")
        val t = ReportRecognisers.recognise("", cutBeforeTrace)!!
        assertEquals("NullPointerException", t.fields["exception"])
        assertEquals("Example App", t.app)
        assertNull(t.anchor)
        assertTrue(t.truncated)
    }

    @Test fun `a forwarded and quoted crash gives the same fields and anchor as the original`() {
        val orig = ReportRecognisers.recognise("Crash", fullCrash)!!
        val fwd = ReportRecognisers.recognise("Fwd: Crash", forwarded(fullCrash))!!
        assertEquals(orig, fwd)
    }

    @Test fun `a PREVIEW crash is never treated as a real crash`() {
        assertNull(ReportRecognisers.recognise("", fullCrash.replace("=== Crash report — Example App ===", "=== Crash report — Example App — PREVIEW ===")))
    }

    @Test fun `the top frame prefers the app package over library frames`() {
        val text = fullCrash.replace("\tat example.Keymap.load(Keymap.kt:10)", "\tat android.view.View.performClick(View.java:1)\n\tat org.example.app.ui.Home.onTap(Home.kt:9)\n\tat example.Keymap.load(Keymap.kt:10)")
        assertEquals("org.example.app.ui.Home.onTap", ReportRecognisers.recognise("", text)!!.fields["topFrame"])
    }

    // ---- feedback

    @Test fun `every feedback fixture draft is recognised with app, version, feature and message`() {
        for (c in feedbackCases) {
            val input = c["input"]!!.jsonObject
            val render = c["expect"]!!.jsonObject.s("render")
            val r = ReportRecognisers.recognise(c["expect"]!!.jsonObject.s("subject"), render)!!
            assertEquals(ReportKind.FEEDBACK, r.kind)
            assertEquals(input.s("app_name"), r.app)
            assertEquals(input.s("app_version"), r.version)
            assertEquals(input.s("feature"), r.fields["feature"])
            assertEquals(input.s("message").trim().take(600), r.fields["message"].orEmpty())
        }
    }

    @Test fun `feedback facts become device context and survive forwarding`() {
        val withFacts = feedbackCases[0]["expect"]!!.jsonObject.s("render")
        val r = ReportRecognisers.recognise("", withFacts)!!
        assertEquals("Pixel 9", r.device)
        assertTrue(r.fields["facts"]!!.contains("Android version: 16"))
        assertEquals(r, ReportRecognisers.recognise("", forwarded(withFacts)))
    }

    @Test fun `a truncated feedback keeps the header and is marked cut short`() {
        val header = feedbackCases[0]["expect"]!!.jsonObject.s("render").lines().first()
        val r = ReportRecognisers.recognise("", header)!!
        assertEquals("Deep previews", r.fields["feature"])
        assertTrue(r.truncated)
    }

    // ---- diagnostics

    @Test fun `every diag-2 sample is recognised with profile, verdict, app, version and device`() {
        for (p in diagSamples) {
            val text = diag(p)
            val r = ReportRecognisers.recognise("Diagnostics", text)!!
            assertEquals(p, ReportKind.DIAGNOSTICS, r.kind)
            assertEquals(p, p, r.fields["profile"])
            val expected = Regex("""\*\*Overall: \S+ (PASS|FAIL|WARN)""").find(text)!!.groupValues[1]
            assertEquals(p, expected, r.fields["verdict"])
            assertEquals("com.asystemofcells.test", r.packageName)
            assertEquals("0.1.0 (1)", r.version)
            assertTrue(r.device!!, r.device!!.startsWith("RedMagic 11 Pro (nubia NX789J)") && r.device!!.contains("Android 16 (API 36)"))
            assertFalse(p, r.truncated)
        }
    }

    @Test fun `failing rows are listed first`() {
        val r = ReportRecognisers.recognise("", diag("audio"))!!
        assertEquals("FAIL", r.fields["verdict"])
        assertTrue(r.fields["findings"]!!, r.fields["findings"]!!.startsWith("FAIL Audio callback — p99 = 1.8 ms"))
        assertEquals("1 fail, 0 warn, 9 pass", r.fields["counts"])
    }

    @Test fun `a truncated diagnostics report is recognised and marked cut short, and a forwarded one matches the original`() {
        val text = diag("ime")
        val cut = text.substringBefore("<!-- diag:section=context -->")
        val r = ReportRecognisers.recognise("", cut)!!
        assertEquals("ime", r.fields["profile"])
        assertEquals("FAIL", r.fields["verdict"])
        assertTrue(r.truncated)
        assertNull(r.packageName)
        assertEquals(ReportRecognisers.recognise("", text), ReportRecognisers.recognise("", forwarded(text)))
    }

    // ---- not a report

    @Test fun `ordinary mail stays plain mail`() {
        assertNull(ReportRecognisers.recognise("Hi", "Hello, the app crashed on my phone yesterday. Please help!"))
        assertNull(ReportRecognisers.recognise("Crash report", "Error: something\nDevice: Pixel"))
        assertNull(ReportRecognisers.recognise("", ""))
    }

    // ---- as signals and incidents

    private fun msg(id: String, body: String, subject: String = "Crash", at: Long = 1_000) =
        MailMessage(uid = at, messageId = id, inReplyTo = null, references = emptyList(), from = "Ann <ann@example.com>", to = listOf("support@x.com"), subject = subject, dateMillis = at, bodyText = body, attachmentNames = emptyList())

    @Test fun `a recognised report becomes an email signal carrying its fields and anchor`() {
        val s = mailSignal("m1", "p", msg("a@x", fullCrash, subject = "my app crashed"), 5)
        assertEquals(com.asoc.ping.domain.model.SignalType.EMAIL, s.type)
        assertEquals("Crash · Example App NullPointerException in Keymap.load", s.title)
        val meta = Json.parseToJsonElement(s.metadataJson!!).jsonObject
        assertEquals("crash|org.example.app|java.lang.NullPointerException|example.Keymap.load", meta.s("reportAnchor"))
        assertEquals("CRASH", meta["report"]!!.jsonObject.s("kind"))
        assertEquals("a@x", (meta["messageIds"] as JsonArray).first().jsonPrimitive.content)
        val lines = ReportSummary.lines(s.metadataJson)!!
        assertEquals("Crash report · Example App 1.2.3 (42) · Nubia RedMagic 11 Pro, Android SDK 34", lines.first())
        assertTrue(lines.contains("Top app frame: example.Keymap.load"))
    }

    @Test fun `unrecognised mail keeps its subject as the title and has no report metadata`() {
        val s = mailSignal("m1", "p", msg("b@x", "just a question", subject = "How do I export?"), 5)
        assertEquals("How do I export?", s.title)
        assertFalse(s.metadataJson!!.contains("report"))
        assertNull(ReportSummary.lines(s.metadataJson))
    }

    @Test fun `twenty copies of one crash become one incident, however differently they were sent`() {
        val signals = (1..20).map { i ->
            val variant = when (i % 4) {
                0 -> fullCrash
                1 -> forwarded(fullCrash)
                2 -> "Hi, my phone number is $i and it keeps closing, very annoying, please fix it asap thanks. Regards user$i\n\n$fullCrash"
                else -> fullCrash.replace("Nubia RedMagic 11 Pro", "Pixel $i").replace("1.2.3 (42)", "1.2.${i} (4$i)")
            }
            mailSignal("m1", "p", msg("c$i@x", variant, subject = "subject number $i unrelated words", at = 1_000L * i), 9)
        }
        val other = mailSignal("m1", "p", msg("z@x", fullCrash.replace("example.Keymap.load", "example.Other.run"), at = 5_000), 9)
        val result = ClusteringEngine(now = { 0 }).cluster(signals + other, emptyList(), emptyMap(), "p")

        assertEquals(2, result.newIncidents.size)
        val crashIncident = result.signalAssignments.getValue(signals.first().sourceKey)
        assertTrue(signals.all { result.signalAssignments[it.sourceKey] == crashIncident })
        assertTrue(result.signalAssignments.getValue(other.sourceKey) != crashIncident)
        // Deterministic: a second run gives identical ids and assignments, whatever the arrival order.
        assertEquals(result, ClusteringEngine(now = { 0 }).cluster((signals + other).reversed(), emptyList(), emptyMap(), "p"))
    }

    @Test fun `a later copy joins the open incident that already holds that crash`() {
        val first = mailSignal("m1", "p", msg("d1@x", fullCrash, subject = "one"), 9)
        val seed = ClusteringEngine(now = { 0 }).cluster(listOf(first), emptyList(), emptyMap(), "p")
        val incident = seed.newIncidents.single()
        val later = mailSignal("m1", "p", msg("d2@x", "Totally different words entirely.\n\n$fullCrash", subject = "two", at = 9_000), 9)
        val r = ClusteringEngine(now = { 0 }).cluster(listOf(later), listOf(incident), mapOf(incident.id to listOf(first.copy(incidentId = incident.id))), "p")
        assertEquals(incident.id, r.signalAssignments.getValue(later.sourceKey))
        assertTrue(r.newIncidents.isEmpty())
    }

    @Test fun `re-ingesting the same message never mints a second signal`() = runTest {
        val dao = FakeSignalDao()
        val repo = SignalRepository(dao)
        val m = msg("e1@x", fullCrash)
        assertTrue(repo.ingestMailMessage("m1", "p", m, 1))
        assertFalse(repo.ingestMailMessage("m1", "p", m, 2))
        assertFalse(repo.ingestMailMessage("m1", "p", m.copy(uid = 99), 3))
        val all = repo.observeAll().first()
        assertEquals(1, all.size)
        assertNotNull(ReportSummary.lines(all.single().metadataJson))
    }

    @Test fun `a reply in the thread joins the report signal and keeps its report fields`() = runTest {
        val repo = SignalRepository(FakeSignalDao())
        repo.ingestMailMessage("m1", "p", msg("f1@x", fullCrash), 1)
        val reply = msg("f2@x", "Thanks, we are looking.").copy(inReplyTo = "f1@x", references = listOf("f1@x"), subject = "Re: Crash")
        assertTrue(repo.ingestMailMessage("m1", "p", reply, 2))
        val s = repo.observeAll().first().single()
        assertTrue(s.body.contains("we are looking"))
        assertEquals("CRASH", Json.parseToJsonElement(s.metadataJson!!).jsonObject["report"]!!.jsonObject.s("kind"))
    }
}
