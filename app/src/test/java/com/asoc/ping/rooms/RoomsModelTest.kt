package com.asoc.ping.rooms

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
import com.asoc.ping.ui.rooms.Dir
import com.asoc.ping.ui.rooms.InboxModel
import com.asoc.ping.ui.rooms.InboxTarget
import com.asoc.ping.ui.rooms.ProjectRows
import com.asoc.ping.ui.rooms.PulseModel
import com.asoc.ping.ui.rooms.RepliesModel
import com.asoc.ping.ui.rooms.ReplyMark
import com.asoc.ping.ui.rooms.Room
import com.asoc.ping.ui.rooms.RoomMap
import com.asoc.ping.ui.rooms.SourceMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomsModelTest {
    private val day = 24L * 3600 * 1000
    private val now = 100 * day
    private val projects = listOf(Project("fotoz", "Fotoz", "csapp:fotoz", 1), Project("inbox", "Inbox", "csapp:inbox", 0))

    private fun sig(key: String, type: SignalType, inc: String?, at: Long, state: ReplyState = ReplyState.NONE, project: String = "fotoz", rating: Int? = null, draft: String? = null) =
        Signal(sourceKey = key, type = type, title = "t-$key", body = "b", authorName = null, rating = rating, createdAt = at, sourceUpdatedAt = at, ingestedAt = at,
            incidentId = inc, replyState = state, projectId = project, replyDraft = draft)

    private fun inc(id: String, status: IncidentStatus = IncidentStatus.OPEN, updated: Long = now) =
        Incident(id, "Incident $id", "", Severity.MEDIUM, status, false, createdAt = 1, updatedAt = updated, projectId = "fotoz")

    // ---- room map
    @Test fun `origin opens the four cardinal rooms and each returns only the way it came`() {
        assertEquals(Room.INCIDENTS, RoomMap.move(Room.INBOX, Dir.NORTH))
        assertEquals(Room.SETTINGS, RoomMap.move(Room.INBOX, Dir.SOUTH))
        assertEquals(Room.PROJECTS, RoomMap.move(Room.INBOX, Dir.WEST))
        assertEquals(Room.REPLIES, RoomMap.move(Room.INBOX, Dir.EAST))
        assertEquals(Room.INBOX, RoomMap.move(Room.INCIDENTS, Dir.SOUTH))
        assertEquals(Room.INBOX, RoomMap.move(Room.PROJECTS, Dir.EAST))
        assertEquals(Room.INCIDENTS, RoomMap.move(Room.INCIDENTS, Dir.NORTH))
        assertEquals(Room.PROJECTS, RoomMap.move(Room.PROJECTS, Dir.NORTH))
    }

    @Test fun `back from any cardinal room is the origin and back at the origin leaves`() {
        Room.entries.filter { it != Room.INBOX }.forEach { assertEquals(Room.INBOX, RoomMap.back(it)) }
        assertNull(RoomMap.back(Room.INBOX))
    }

    @Test fun `right-to-left mirrors west and east only`() {
        assertEquals(Dir.EAST, RoomMap.physical(Dir.WEST, rtl = true))
        assertEquals(Dir.WEST, RoomMap.physical(Dir.EAST, rtl = true))
        assertEquals(Dir.NORTH, RoomMap.physical(Dir.NORTH, rtl = true))
        assertEquals(Dir.WEST, RoomMap.physical(Dir.WEST, rtl = false))
        assertEquals(Room.entries.toSet(), RoomMap.compass.toSet())
    }

    // ---- inbox
    @Test fun `inbox sections - needs you, open newest unanswered first, quiet for the rest`() {
        val signals = listOf(
            sig("play:x:1", SignalType.PLAY_REVIEW, "a", now - 2 * day),
            sig("play:x:2", SignalType.PLAY_REVIEW, "b", now - 1 * day),
            sig("github:o/r#1", SignalType.GITHUB_ISSUE, "c", now - 3 * day, ReplyState.SENT),
            sig("play:x:3", SignalType.PLAY_REVIEW, "d", now - 30 * day),
            sig("play:x:4", SignalType.PLAY_REVIEW, "e", now - day, ReplyState.FAILED),
            sig("manual:1", SignalType.MANUAL, "f", now),
            sig("mail:m:z", SignalType.EMAIL, null, now - 1000, project = "inbox"),
        )
        val pending = listOf(SuggestionEntity("s1", "INCIDENT", "c", "TRIAGE", "{}", "LOCAL", "m", "v1", now - 500, "PENDING"),
            SuggestionEntity("s2", "INCIDENT", "fotoz", "DIGEST", "{}", "LOCAL", "m", "v1", now, "PENDING"))
        val incidents = listOf(inc("a"), inc("b"), inc("c"), inc("d"), inc("e"), inc("f"), inc("g", IncidentStatus.RESOLVED))
        val box = InboxModel.build(projects, incidents, signals, pending, now)

        assertEquals(listOf("suggestion:s1", "ungrouped:inbox", "failed:play:x:4"), box.needsYou.map { it.key })
        assertEquals(InboxTarget.Incident("c"), box.needsYou[0].target)
        assertEquals(InboxTarget.Sync, box.needsYou[1].target)
        assertEquals("Inbox", box.needsYou[1].app)
        assertEquals(InboxTarget.Reply("play:x:4"), box.needsYou[2].target)
        assertEquals(listOf("open:b", "open:a"), box.open.map { it.key })
        assertEquals("★", box.open[0].glyph); assertEquals("Fotoz", box.open[0].app)
        // replied (c), outside the window (d), failed-only (e, already under needs you), no reply channel (f) are quiet; resolved (g) is gone
        assertEquals(setOf("quiet:c", "quiet:d", "quiet:e", "quiet:f"), box.quiet.map { it.key }.toSet())
        assertTrue(InboxModel.build(projects, emptyList(), emptyList(), emptyList(), now).isEmpty)
        assertEquals("3 h", InboxModel.age(now, now - 3 * 3600_000))
    }

    // ---- replies
    @Test fun `replies - drafts, the append-only sent log with issues and hand-offs, and failures with their last reason`() {
        val signals = listOf(
            sig("play:x:1", SignalType.PLAY_REVIEW, "a", 10, ReplyState.DRAFTED, draft = "Thanks"),
            sig("play:x:2", SignalType.PLAY_REVIEW, "a", 20, ReplyState.FAILED),
            sig("mail:m:3", SignalType.EMAIL, "b", 30, ReplyState.NONE),
        )
        val log = listOf(
            ReplyLogEntity(1, "play:x:2", "first try", 100, "FAILED", 500, "play"),
            ReplyLogEntity(2, "play:x:2", "second try", 200, "FAILED", 403, "play"),
            ReplyLogEntity(3, "mail:m:3", "body", 300, "HANDED_OFF", null, "mailto:a@x"),
            ReplyLogEntity(4, "incident:b", "Crash\n\nDetails", 400, "SENT", 201, "https://github.com/o/r/issues/9"),
        )
        val r = RepliesModel.build(signals, log)
        assertEquals(listOf("play:x:1"), r.drafts.map { it.sourceKey })
        assertEquals(listOf(ReplyMark.CREATED, ReplyMark.HANDED_OFF), r.sent.map { it.mark })
        assertEquals("Crash", r.sent[0].title); assertEquals("Details", r.sent[0].text); assertEquals("b", r.sent[0].incidentId)
        assertEquals(1, r.failed.size)
        assertEquals(403, r.failed[0].httpStatus); assertEquals("second try", r.failed[0].text)
    }

    // ---- pulse
    @Test fun `pulse counts the window only and ranks top incidents by signals in the window`() {
        val signals = listOf(
            sig("play:x:1", SignalType.PLAY_REVIEW, "a", now - day, rating = 1),
            sig("play:x:2", SignalType.PLAY_REVIEW, "a", now - day, rating = 5),
            sig("github:o/r#1", SignalType.GITHUB_ISSUE, "b", now - 2 * day, ReplyState.SENT),
            sig("play:x:9", SignalType.PLAY_REVIEW, "b", now - 20 * day),
        )
        val p = PulseModel.build(projects, listOf(inc("a"), inc("b"), inc("c", IncidentStatus.DISMISSED)), signals, now)
        assertEquals(3, p.total)
        assertEquals(mapOf(SignalType.PLAY_REVIEW to 2, SignalType.GITHUB_ISSUE to 1), p.bySource)
        assertEquals(listOf("Fotoz" to 3), p.byProject)
        assertEquals(1, p.lowRatings)
        assertEquals(2, p.unanswered)
        assertEquals(2, p.openIncidents)
        assertEquals(listOf("a" to 2, "b" to 1), p.top.map { it.incident.id to it.signalsInWindow })
    }

    // ---- projects
    @Test fun `project rows carry each source's connection mark and the unanswered count`() {
        val sources = listOf(
            ProjectSource(1, "fotoz", SourceKind.GITHUB_REPO, "o/r", true),
            ProjectSource(2, "fotoz", SourceKind.PLAY_PACKAGE, "com.x", true),
            ProjectSource(3, "fotoz", SourceKind.MAILBOX_FILTER, "\"[Fotoz]\"", true),
            ProjectSource(4, "fotoz", SourceKind.GITHUB_REPO, "o/new", true),
            ProjectSource(5, "fotoz", SourceKind.GITHUB_REPO, "o/off", false),
        )
        val health = listOf(SourceHealthEntity("github:o/r", 5, null, null), SourceHealthEntity("play:com.x", null, 6, "Google Play refused the service account."))
        val rows = ProjectRows.build(projects, sources, health, listOf(sig("play:x:1", SignalType.PLAY_REVIEW, "a", 1), sig("manual:1", SignalType.MANUAL, "a", 1)))
        val f = rows.first { it.project.id == "fotoz" }
        assertEquals(listOf(SourceMark.WORKING, SourceMark.FAILING, SourceMark.ROUTING, SourceMark.UNCHECKED), f.sources.map { it.mark })
        assertEquals("Google Play refused the service account.", f.sources[1].error)
        assertEquals(1, f.unanswered)
        assertEquals(0, rows.first { it.project.id == "inbox" }.unanswered)
    }
}
