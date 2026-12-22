package com.asoc.ping.plan

import com.asoc.ping.data.plan.FeedbackKind
import com.asoc.ping.data.plan.IssueRefs
import com.asoc.ping.data.plan.LinkedIssueRefresher
import com.asoc.ping.data.plan.PlanSlot
import com.asoc.ping.data.plan.PlanState
import com.asoc.ping.data.plan.PlanStore
import com.asoc.ping.data.plan.ReleasePlanner
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Release plan (beta): ranking, pull up / push back / ship, kinds, linked issues and their state. All local. */
class ReleasePlanTest {
    private fun inc(id: String, sev: Severity = Severity.MEDIUM, status: IncidentStatus = IncidentStatus.OPEN, project: String = "p", updated: Long = 0) =
        Incident(id, "Title $id", "", sev, status, false, createdAt = 0, updatedAt = updated, projectId = project)

    private fun sig(key: String, incident: String, type: SignalType = SignalType.EMAIL, rating: Int? = null, meta: String? = null) =
        Signal(sourceKey = key, type = type, title = key, body = "", authorName = null, rating = rating, createdAt = 0, sourceUpdatedAt = 0, ingestedAt = 0,
            incidentId = incident, projectId = "p", metadataJson = meta)

    private class Box(var text: String? = null)
    private fun store(box: Box = Box()) = PlanStore(load = { box.text }, save = { box.text = it }, now = { 1000L })

    @Test fun `demand counts reports, low stars and crashes, and words read plainly`() {
        val d = ReleasePlanner.demand(inc("a", Severity.HIGH), listOf(
            sig("r1", "a", SignalType.PLAY_REVIEW, rating = 1), sig("r2", "a", SignalType.PLAY_REVIEW, rating = 4),
            sig("m1", "a", meta = """{"reportAnchor":"crash|x|NPE|f"}"""),
        ))
        assertEquals(3, d.reports); assertEquals(1, d.lowStars); assertEquals(1, d.crashes)
        assertEquals(3 + 2 + 2 + 3, d.score)
        assertEquals("3 reports · 1 low star · crash", d.words())
    }

    @Test fun `ranking is deterministic and only open or acknowledged incidents of the project are planned`() {
        val incidents = listOf(inc("a"), inc("b", Severity.CRITICAL), inc("c", status = IncidentStatus.RESOLVED), inc("d", project = "other"), inc("e", status = IncidentStatus.ACKNOWLEDGED))
        val signals = mapOf("a" to listOf(sig("1", "a"), sig("2", "a")), "b" to listOf(sig("3", "b")))
        val st = PlanState(incidents = mapOf("e" to com.asoc.ping.data.plan.IncidentPlan(slot = PlanSlot.LATER)))
        val p1 = ReleasePlanner.plan("p", incidents, signals, st)
        val p2 = ReleasePlanner.plan("p", incidents.reversed(), signals, st)
        assertEquals(listOf("b", "a"), p1.unplanned.map { it.incident.id })
        assertEquals(p1.unplanned.map { it.incident.id }, p2.unplanned.map { it.incident.id })
        assertEquals(listOf("e"), p1.laterRows.map { it.incident.id })
        assertTrue(p1.nextRows.isEmpty())
    }

    @Test fun `pull up, push back, unplan and ship move incidents and persist`() {
        val box = Box()
        val s = store(box)
        s.setNext("p", " 1.3.0 ", "Fixes the crash")
        s.setSlot("a", PlanSlot.NEXT); s.setSlot("b", PlanSlot.NEXT); s.setKind("a", FeedbackKind.BUG)
        s.setSlot("b", PlanSlot.LATER)
        assertEquals(PlanSlot.LATER, s.state.value.of("b").slot)
        // A fresh store reads back what was saved.
        val again = store(box)
        assertEquals("1.3.0", again.state.value.nextOf("p").version)
        assertEquals(PlanSlot.NEXT, again.state.value.of("a").slot)
        again.shipped("p", setOf("a"))
        assertNull(again.state.value.of("a").slot)
        assertEquals(FeedbackKind.BUG, again.state.value.of("a").kind) // kinds survive shipping
        assertEquals("", again.state.value.nextOf("p").version)          // next release starts empty
        assertEquals(PlanSlot.LATER, again.state.value.of("b").slot)
        again.setSlot("b", null)
        assertTrue("an empty plan leaves no row behind", "b" !in again.state.value.incidents)
    }

    @Test fun `merge carries the strongest plan to the survivor`() {
        val s = store()
        s.setSlot("x", PlanSlot.LATER); s.setSlot("y", PlanSlot.NEXT); s.linkIssue("y", "me/app", 7)
        s.carryOnMerge("x", listOf("y"))
        val p = s.state.value.of("x")
        assertEquals(PlanSlot.NEXT, p.slot); assertEquals(7, p.issue?.number)
        assertTrue("y" !in s.state.value.incidents)
    }

    @Test fun `issue references parse in the forms a person types`() {
        assertEquals("me/app" to 12, IssueRefs.parse("me/app#12", null))
        assertEquals("me/app" to 12, IssueRefs.parse("#12", "me/app"))
        assertNull(IssueRefs.parse("#12", null))
        assertEquals("me/app" to 3, IssueRefs.parse("https://github.com/me/app/issues/3", null))
        assertEquals("me/app" to 3, IssueRefs.parse("https://github.com/me/app/issues/3#issuecomment-1", null))
        assertNull(IssueRefs.parse("twelve", "me/app"))
        assertNull(IssueRefs.parse("https://example.com/me/app/issues/3", null))
    }

    @Test fun `linked issue state is read, recorded, and a failure keeps the last state`() = runBlocking {
        val s = store()
        s.linkIssue("a", "me/app", 1); s.linkIssue("b", "me/app", 2, state = "closed"); s.linkIssue("c", "me/app", 3)
        var calls = mutableListOf<Int>()
        val r = LinkedIssueRefresher(s, fetchState = { _, n -> calls.add(n); if (n == 3) error("HTTP 404") else "closed" }, io = Dispatchers.Unconfined)
        assertEquals(1, r.refreshAll())
        assertEquals(listOf(1, 3), calls) // a known-closed issue isn't read again
        assertEquals("closed", s.state.value.of("a").issue?.state)
        assertEquals(1000L, s.state.value.of("a").issue?.checkedAt)
        assertNull(s.state.value.of("c").issue?.state)
        assertEquals("https://github.com/me/app/issues/3", s.state.value.of("c").issue?.url)
    }

    @Test fun `a corrupt saved plan loads as empty rather than crashing`() {
        val s = store(Box("{not json"))
        assertTrue(s.state.value.incidents.isEmpty())
    }

    @Test fun `a live incident whose linked issue closed needs the human in the Inbox`() {
        val projects = listOf(com.asoc.ping.domain.model.Project("p", "App", "github:me/app", 1))
        val box = com.asoc.ping.ui.rooms.InboxModel.build(projects, listOf(inc("a"), inc("b", status = IncidentStatus.RESOLVED)), emptyList(), emptyList(), now = 10, issueClosed = setOf("a", "b"))
        assertEquals(listOf("issue-closed:a"), box.needsYou.map { it.key })
        assertEquals("Closed on GitHub", box.needsYou.single().mark)
    }
}
