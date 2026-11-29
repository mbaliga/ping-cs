package com.asoc.ping.outbound

import com.asoc.ping.data.github.GithubIssueRef
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.IssueDraft
import com.asoc.ping.domain.model.MailHandoff
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyChannelTest {
    private fun sig(key: String, type: SignalType, title: String = "T", author: String? = null, meta: String? = null) =
        Signal(sourceKey = key, type = type, title = title, body = "private body text", authorName = author, rating = null, createdAt = 1, sourceUpdatedAt = 1, ingestedAt = 1, metadataJson = meta)

    @Test fun `each signal shows where it came from and which reply channel it supports`() {
        val play = sig("play:com.x:r1", SignalType.PLAY_REVIEW)
        val backfill = sig("play-backfill:com.x:abc", SignalType.PLAY_REVIEW)
        val gh = sig("github:o/r#12", SignalType.GITHUB_ISSUE)
        val mail = sig("mail:m1:a@x", SignalType.EMAIL, meta = """{"from":"Ann <ann@example.com>","messageIds":["a@x"]}""")
        val manual = sig("manual:1", SignalType.MANUAL)
        assertEquals(ReplyChannel.PLAY, ReplyChannels.of(play))
        assertEquals(ReplyChannel.NONE, ReplyChannels.of(backfill))
        assertEquals(ReplyChannel.GITHUB_COMMENT, ReplyChannels.of(gh))
        assertEquals(ReplyChannel.EMAIL_HANDOFF, ReplyChannels.of(mail))
        assertEquals(ReplyChannel.NONE, ReplyChannels.of(manual))
        assertEquals("Play review · com.x", ReplyChannels.origin(play))
        assertEquals("Play review · imported report", ReplyChannels.origin(backfill))
        assertEquals("GitHub issue · o/r#12", ReplyChannels.origin(gh))
        assertEquals("Email · ann@example.com", ReplyChannels.origin(mail))
    }

    @Test fun `github issue keys parse and malformed ones do not`() {
        assertEquals(GithubIssueRef("o", "r.x", 12), GithubIssueRef.parse("github:o/r.x#12"))
        assertNull(GithubIssueRef.parse("github:o/r"))
        assertNull(GithubIssueRef.parse("play:com.x:1"))
    }

    @Test fun `mail hand-off fills recipient, subject, In-Reply-To and body, and encodes them`() {
        val mail = sig("mail:m1:a@x", SignalType.EMAIL, title = "Crash on start", meta = """{"from":"Ann <ann@example.com>","messageIds":["first@x","last@x"]}""")
        val d = MailHandoff.build(mail, "Thanks & sorry!\nFixed in 1.2")
        assertEquals("ann@example.com", d.to)
        assertEquals("Re: Crash on start", d.subject)
        assertEquals("<last@x>", d.inReplyTo)
        val uri = d.mailtoUri
        assertTrue(uri, uri.startsWith("mailto:ann%40example.com?subject=Re%3A%20Crash%20on%20start&body=Thanks%20%26%20sorry%21%0AFixed%20in%201.2"))
        assertTrue(uri.endsWith("&In-Reply-To=%3Clast%40x%3E"))
    }

    @Test fun `an existing Re prefix is kept and a missing message id is omitted`() {
        val d = MailHandoff.build(sig("mail:m:z", SignalType.EMAIL, title = "re: hi", author = "bob@x.org"), "ok")
        assertEquals("re: hi", d.subject)
        assertEquals("bob@x.org", d.to)
        assertNull(d.inReplyTo)
        assertFalse(d.mailtoUri.contains("In-Reply-To"))
    }

    @Test fun `issue draft leaves out review and mail text and addresses`() {
        val inc = Incident("inc_1", "Crash on start", "Users report a crash.", Severity.HIGH, IncidentStatus.OPEN, false, createdAt = 1, updatedAt = 1)
        val body = IssueDraft.body(inc, listOf(
            sig("play:com.x:r1", SignalType.PLAY_REVIEW, author = "Reviewer Name"),
            sig("mail:m:a", SignalType.EMAIL, meta = """{"from":"secret@example.com"}"""),
            sig("github:o/r#3", SignalType.GITHUB_ISSUE),
        ))
        assertEquals("Crash on start", IssueDraft.title(inc))
        assertTrue(body, body.contains("Users report a crash."))
        assertTrue(body, body.contains("Related: o/r#3"))
        assertTrue(body, body.contains("inc_1"))
        assertFalse(body.contains("private body text") || body.contains("Reviewer Name") || body.contains("secret@example.com"))
    }
}
