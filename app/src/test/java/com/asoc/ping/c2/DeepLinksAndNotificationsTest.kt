package com.asoc.ping.c2

import com.asoc.ping.data.notify.NotificationPlanner
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.ui.nav.DeepLinks
import com.asoc.ping.widget.WidgetTap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinksAndNotificationsTest {
    @Test fun `deep links round-trip incident ids and source keys with any punctuation`() {
        for (key in listOf("github:me/app#12", "play:com.x:gp:AOq-x_1", "mail:m1:<a b@x.org>")) {
            assertEquals(WidgetTap.Reply(key), DeepLinks.parse(DeepLinks.signal(key)))
        }
        assertEquals(WidgetTap.Incident("inc_ab12"), DeepLinks.parse(DeepLinks.incident("inc_ab12")))
        assertEquals(WidgetTap.Home(), DeepLinks.parse(DeepLinks.INBOX))
    }

    @Test fun `anything else opens nothing`() {
        assertNull(DeepLinks.parse("https://ping/incident/x"))
        assertNull(DeepLinks.parse("ping://send/everything"))
        assertNull(DeepLinks.parse("ping://incident/"))
        assertNull(DeepLinks.parse("ping://incident/a%0Ab")) // control characters refused
        assertNull(DeepLinks.parse("ping://signal/" + "x".repeat(600)))
        assertNull(DeepLinks.parse(null))
    }

    private val projects = listOf(Project("fotoz", "Fotoz", "csapp:fotoz", 1), Project("notes", "Notes", "csapp:notes", 2))
    private fun sig(key: String, type: SignalType, at: Long, project: String = "fotoz", inc: String? = "inc_1", state: ReplyState = ReplyState.NONE) =
        Signal(sourceKey = key, type = type, title = "t $key", body = "", authorName = "Private Person", rating = null, createdAt = at, sourceUpdatedAt = at, ingestedAt = at,
            incidentId = inc, replyState = state, projectId = project)

    @Test fun `one notification per app, only new unanswered answerable signals, counts only on the lock screen`() {
        val signals = listOf(
            sig("play:x:1", SignalType.PLAY_REVIEW, 200), sig("play:x:2", SignalType.PLAY_REVIEW, 300),
            sig("github:o/r#1", SignalType.GITHUB_ISSUE, 250, project = "notes", inc = "inc_9"),
            sig("play:x:3", SignalType.PLAY_REVIEW, 400, state = ReplyState.SENT), // already answered
            sig("manual:1", SignalType.MANUAL, 400), // no reply channel
            sig("play:x:0", SignalType.PLAY_REVIEW, 50), // before the watermark
        )
        val plan = NotificationPlanner.plan(projects, signals, since = 100)
        assertEquals(listOf("fotoz", "notes"), plan.map { it.projectId })
        val f = plan[0]
        assertEquals("2 new in Fotoz", f.title); assertEquals("t play:x:2", f.text); assertEquals(DeepLinks.INBOX, f.link)
        assertEquals("2 new signals", f.publicText)
        assertFalse(f.publicText.contains("Private") || f.publicText.contains("t play"))
        val n = plan[1]
        assertEquals("New in Notes", n.title); assertEquals(DeepLinks.incident("inc_9"), n.link)
        assertEquals("1 new signal", n.publicText)
        assertTrue(NotificationPlanner.plan(projects, signals, since = 1000).isEmpty())
    }

    @Test fun `an ungrouped signal links to itself and the watermark never moves back`() {
        val s = listOf(sig("mail:m:z", SignalType.EMAIL, 500, inc = null))
        assertEquals(DeepLinks.signal("mail:m:z"), NotificationPlanner.plan(projects, s, 0).single().link)
        assertEquals(500, NotificationPlanner.nextWatermark(s, 0))
        assertEquals(900, NotificationPlanner.nextWatermark(s, 900))
        assertEquals(900, NotificationPlanner.nextWatermark(emptyList(), 900))
    }
}
