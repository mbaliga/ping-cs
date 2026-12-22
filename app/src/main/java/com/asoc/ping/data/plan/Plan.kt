package com.asoc.ping.data.plan

import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What kind of feedback an incident is. Set by the human; never guessed. */
@Serializable
enum class FeedbackKind { BUG, REQUEST, QUESTION, PRAISE }

/** Where an incident sits in its project's release plan. Absent = not planned. */
@Serializable
enum class PlanSlot { NEXT, LATER }

/** A GitHub issue an incident is tracked in: created from Ping, or linked by hand. State is read-only from GitHub. */
@Serializable
data class LinkedIssue(
    val repo: String,
    val number: Int,
    val url: String,
    /** "open", "closed", or null when not read yet. */
    val state: String? = null,
    val checkedAt: Long? = null,
)

/** Everything Ping keeps about planning one incident. Local only; never exported, never sent. */
@Serializable
data class IncidentPlan(
    val kind: FeedbackKind? = null,
    val slot: PlanSlot? = null,
    val issue: LinkedIssue? = null,
) {
    val isEmpty get() = kind == null && slot == null && issue == null
}

/** The version and notes of a project's next release, typed by the human. */
@Serializable
data class NextRelease(val version: String = "", val notes: String = "")

@Serializable
data class PlanState(
    val incidents: Map<String, IncidentPlan> = emptyMap(),
    val next: Map<String, NextRelease> = emptyMap(),
) {
    fun of(incidentId: String) = incidents[incidentId] ?: IncidentPlan()
    fun nextOf(projectId: String) = next[projectId] ?: NextRelease()

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        fun decode(text: String?): PlanState = text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: PlanState()
        fun encode(state: PlanState): String = json.encodeToString(serializer(), state)
    }
}

/** How many people one incident reaches, in numbers a human can check. */
data class Demand(val reports: Int, val lowStars: Int, val crashes: Int, val score: Int) {
    /** Plain words, e.g. "5 reports · 2 low stars · crash". */
    fun words(): String = buildList {
        add(if (reports == 1) "1 report" else "$reports reports")
        if (lowStars > 0) add(if (lowStars == 1) "1 low star" else "$lowStars low stars")
        if (crashes > 0) add(if (crashes == 1) "crash" else "$crashes crashes")
    }.joinToString(" · ")
}

data class PlanRow(val incident: Incident, val plan: IncidentPlan, val demand: Demand)

/** One project's plan, ready to draw: what's in Next, what's Later, and what isn't planned yet. */
data class ProjectPlan(
    val next: NextRelease,
    val nextRows: List<PlanRow>,
    val laterRows: List<PlanRow>,
    val unplanned: List<PlanRow>,
)

/** Deterministic ranking: same incidents and signals in, same order out. */
object ReleasePlanner {
    private fun severityWeight(s: Severity) = when (s) {
        Severity.CRITICAL -> 6; Severity.HIGH -> 3; Severity.MEDIUM -> 1; Severity.LOW -> 0
    }

    private fun isCrash(s: Signal): Boolean {
        val m = s.metadataJson ?: return false
        return m.contains("\"reportAnchor\"") || m.contains("\"kind\":\"CRASH\"")
    }

    fun demand(incident: Incident, signals: List<Signal>): Demand {
        val reports = signals.size
        val lowStars = signals.count { it.type == SignalType.PLAY_REVIEW && (it.rating ?: 5) <= 2 }
        val crashes = signals.count(::isCrash)
        return Demand(reports, lowStars, crashes, reports + 2 * lowStars + 2 * crashes + severityWeight(incident.severity))
    }

    private val live = setOf(IncidentStatus.OPEN, IncidentStatus.ACKNOWLEDGED)

    /** Rows for one project. Only open or acknowledged incidents are planned; resolved ones drop out. */
    fun plan(projectId: String, incidents: List<Incident>, signalsByIncident: Map<String, List<Signal>>, state: PlanState): ProjectPlan {
        val rows = incidents
            .filter { it.projectId == projectId && it.status in live }
            .map { PlanRow(it, state.of(it.id), demand(it, signalsByIncident[it.id].orEmpty())) }
            .sortedWith(compareByDescending<PlanRow> { it.demand.score }.thenByDescending { it.incident.updatedAt }.thenBy { it.incident.id })
        return ProjectPlan(
            next = state.nextOf(projectId),
            nextRows = rows.filter { it.plan.slot == PlanSlot.NEXT },
            laterRows = rows.filter { it.plan.slot == PlanSlot.LATER },
            unplanned = rows.filter { it.plan.slot == null },
        )
    }
}

/** Parses "owner/repo#12", "#12" (with a default repo) or a github.com issue URL. */
object IssueRefs {
    private val short = Regex("""^\s*([\w.-]+/[\w.-]+)?#(\d+)\s*$""")
    private val url = Regex("""^\s*https://github\.com/([\w.-]+/[\w.-]+)/(?:issues|pull)/(\d+)\S*\s*$""")

    fun parse(text: String, defaultRepo: String?): Pair<String, Int>? {
        url.matchEntire(text)?.let { m -> return m.groupValues[1] to (m.groupValues[2].toIntOrNull() ?: return null) }
        short.matchEntire(text)?.let { m ->
            val repo = m.groupValues[1].ifBlank { defaultRepo ?: return null }
            return repo to (m.groupValues[2].toIntOrNull() ?: return null)
        }
        return null
    }

    fun url(repo: String, number: Int) = "https://github.com/$repo/issues/$number"
}
