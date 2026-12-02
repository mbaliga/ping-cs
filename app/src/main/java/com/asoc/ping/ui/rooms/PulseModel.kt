package com.asoc.ping.ui.rooms

import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType

data class PulseTop(val incident: Incident, val signalsInWindow: Int)

/** Z-out from the Inbox: the week at a glance (04-ROOMS-UX §2). Counts only; no AI. */
data class Pulse(
    val windowDays: Int,
    val total: Int,
    val bySource: Map<SignalType, Int>,
    val byProject: List<Pair<String, Int>>,
    val lowRatings: Int,
    val unanswered: Int,
    val openIncidents: Int,
    val top: List<PulseTop>,
)

object PulseModel {
    fun build(projects: List<Project>, incidents: List<Incident>, signals: List<Signal>, now: Long, windowDays: Int = 7): Pulse {
        val since = now - windowDays * 24L * 3600 * 1000
        val recent = signals.filter { it.createdAt >= since }
        val names = projects.associate { it.id to it.name }
        val inWindowByIncident = recent.filter { it.incidentId != null }.groupingBy { it.incidentId!! }.eachCount()
        val live = incidents.filter { it.status == IncidentStatus.OPEN || it.status == IncidentStatus.ACKNOWLEDGED }
        return Pulse(
            windowDays = windowDays,
            total = recent.size,
            bySource = SignalType.entries.associateWith { t -> recent.count { it.type == t } }.filterValues { it > 0 },
            byProject = recent.groupingBy { it.projectId }.eachCount().map { (pid, n) -> (names[pid] ?: pid) to n }.sortedByDescending { it.second },
            lowRatings = recent.count { (it.rating ?: 5) <= 2 },
            unanswered = recent.count { ReplyChannels.of(it) != ReplyChannel.NONE && it.replyState == ReplyState.NONE },
            openIncidents = live.size,
            top = live.mapNotNull { inc -> inWindowByIncident[inc.id]?.let { PulseTop(inc, it) } }
                .sortedWith(compareByDescending<PulseTop> { it.signalsInWindow }.thenBy { it.incident.id }).take(5),
        )
    }
}
