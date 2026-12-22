package com.asoc.ping.ui.rooms

import com.asoc.ping.data.db.entities.SuggestionEntity
import com.asoc.ping.domain.model.INBOX_PROJECT_ID
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.ui.components.Marks

/** Where tapping an Inbox line goes. A tap only ever opens a screen or starts a sync the user asked for. */
sealed interface InboxTarget {
    data class Incident(val id: String) : InboxTarget
    data class Reply(val sourceKey: String) : InboxTarget
    data object Sync : InboxTarget
}

/** One line: mark (glyph + label) · app · one line of text · when. */
data class InboxItem(
    val key: String,
    val glyph: String,
    val mark: String,
    val app: String,
    val text: String,
    val at: Long,
    val target: InboxTarget,
)

data class Inbox(val needsYou: List<InboxItem>, val open: List<InboxItem>, val quiet: List<InboxItem>, val snoozed: Int = 0) {
    val isEmpty get() = needsYou.isEmpty() && open.isEmpty() && quiet.isEmpty()
}

/**
 * The origin room: what needs the human, ordered by the engine, never by AI (04-ROOMS-UX §3).
 * Needs you = failed sends, suggestions to accept or reject, live incidents whose linked issue closed, signals not yet grouped.
 * Open = live incidents whose newest unanswered signal is inside the window, newest first.
 * Quiet = every other live incident.
 */
object InboxModel {
    const val WINDOW_MILLIS = 7L * 24 * 3600 * 1000

    private val live = setOf(IncidentStatus.OPEN, IncidentStatus.ACKNOWLEDGED)

    fun build(
        projects: List<Project>,
        incidents: List<Incident>,
        signals: List<Signal>,
        pending: List<SuggestionEntity>,
        now: Long,
        windowMillis: Long = WINDOW_MILLIS,
        /** incidentId -> until: snoozed incidents leave Open and Quiet until then (needs-you items stay). */
        snoozedUntil: Map<String, Long> = emptyMap(),
        /** Incidents whose linked GitHub issue is closed: a live one needs the human to resolve it (or reopen the issue). */
        issueClosed: Set<String> = emptySet(),
    ): Inbox {
        val names = projects.associate { it.id to it.name } + (INBOX_PROJECT_ID to (projects.firstOrNull { it.id == INBOX_PROJECT_ID }?.name ?: "Inbox"))
        fun app(projectId: String) = names[projectId] ?: projectId
        val byIncident = signals.filter { it.incidentId != null }.groupBy { it.incidentId!! }
        val incidentById = incidents.associateBy { it.id }
        val signalByKey = signals.associateBy { it.sourceKey }

        val needs = buildList {
            signals.filter { it.replyState == ReplyState.FAILED }.forEach { s ->
                add(InboxItem("failed:${s.sourceKey}", "✕", "Reply not sent", app(s.projectId), s.title, s.repliedAt ?: s.sourceUpdatedAt, InboxTarget.Reply(s.sourceKey)))
            }
            pending.filter { it.state == "PENDING" && it.kind != "DIGEST" }.forEach { p ->
                val incident = incidentById[p.targetId] ?: p.targetId.split("+").firstNotNullOfOrNull { incidentById[it] }
                    ?: signalByKey[p.targetId]?.incidentId?.let { incidentById[it] }
                if (incident != null) {
                    val what = when (p.kind) { "TRIAGE" -> "Triage"; "MERGE" -> "Merge"; "REPLY_DRAFT" -> "Draft"; else -> p.kind.lowercase() }
                    add(InboxItem("suggestion:${p.id}", "◇", "$what suggested", app(incident.projectId), incident.title, p.createdAt, InboxTarget.Incident(incident.id)))
                }
            }
            incidents.filter { it.id in issueClosed && it.status in live }.forEach { inc ->
                val m = Marks.issueState("closed")
                add(InboxItem("issue-closed:${inc.id}", m.glyph, m.label, app(inc.projectId), inc.title, inc.updatedAt, InboxTarget.Incident(inc.id)))
            }
            signals.filter { it.incidentId == null }.groupBy { it.projectId }.forEach { (pid, list) ->
                add(InboxItem("ungrouped:$pid", "◌", "Not yet grouped", app(pid), if (list.size == 1) "1 new signal. Sync to group it." else "${list.size} new signals. Sync to group them.", list.maxOf { it.ingestedAt }, InboxTarget.Sync))
            }
        }.sortedByDescending { it.at }

        val open = mutableListOf<InboxItem>()
        val quiet = mutableListOf<InboxItem>()
        val snoozedNow = snoozedUntil.filterValues { it > now }.keys
        for (inc in incidents.filter { it.status in live && it.id !in snoozedNow }) {
            val members = byIncident[inc.id].orEmpty()
            val unanswered = members
                .filter { ReplyChannels.of(it) != ReplyChannel.NONE && (it.replyState == ReplyState.NONE || it.replyState == ReplyState.DRAFTED) }
                .maxByOrNull { it.createdAt }
            if (unanswered != null && now - unanswered.createdAt <= windowMillis) {
                val m = Marks.channel(unanswered.type)
                open += InboxItem("open:${inc.id}", m.glyph, m.label, app(inc.projectId), inc.title, unanswered.createdAt, InboxTarget.Incident(inc.id))
            } else {
                val m = Marks.status(inc.status)
                quiet += InboxItem("quiet:${inc.id}", m.glyph, m.label, app(inc.projectId), inc.title, inc.updatedAt, InboxTarget.Incident(inc.id))
            }
        }
        return Inbox(needs, open.sortedByDescending { it.at }, quiet.sortedByDescending { it.at }, incidents.count { it.status in live && it.id in snoozedNow })
    }

    /** "now", "5 min", "3 h", "2 d": compact age for a one-line row. */
    fun age(now: Long, at: Long): String {
        val m = ((now - at) / 60_000).coerceAtLeast(0)
        return when { m < 1 -> "now"; m < 60 -> "$m min"; m < 60 * 24 -> "${m / 60} h"; else -> "${m / (60 * 24)} d" }
    }
}
