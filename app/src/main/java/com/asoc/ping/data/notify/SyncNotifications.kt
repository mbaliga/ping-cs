package com.asoc.ping.data.notify

import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.ui.nav.DeepLinks

/** One notification: new unanswered signals in one project since the last notified sync. */
data class PlannedNotification(
    val projectId: String,
    val title: String,
    val text: String,
    /** Lock-screen text: counts only, no titles or names. */
    val publicText: String,
    val link: String,
    val count: Int,
)

/**
 * Plans the opt-in "new signals" notifications after a background sync (WP-C2). Grouped per project;
 * only signals that can be answered and are still unanswered; only those ingested after [since].
 * A failed send cannot happen in the background (every send is a human hold), so there is no
 * failed-send notification to plan here.
 */
object NotificationPlanner {
    fun plan(projects: List<Project>, signals: List<Signal>, since: Long): List<PlannedNotification> {
        val names = projects.associate { it.id to it.name }
        return signals
            .filter { it.ingestedAt > since && it.replyState == ReplyState.NONE && ReplyChannels.of(it) != ReplyChannel.NONE }
            .groupBy { it.projectId }
            .toSortedMap()
            .map { (pid, list) ->
                val name = names[pid] ?: pid
                val newest = list.maxBy { it.ingestedAt }
                val link = if (list.size == 1) {
                    newest.incidentId?.let(DeepLinks::incident) ?: DeepLinks.signal(newest.sourceKey)
                } else DeepLinks.INBOX
                PlannedNotification(
                    projectId = pid,
                    title = if (list.size == 1) "New in $name" else "${list.size} new in $name",
                    text = newest.title,
                    publicText = if (list.size == 1) "1 new signal" else "${list.size} new signals",
                    link = link,
                    count = list.size,
                )
            }
    }

    /** The watermark to store after notifying: the newest ingestion seen, never moving backwards. */
    fun nextWatermark(signals: List<Signal>, since: Long): Long = maxOf(since, signals.maxOfOrNull { it.ingestedAt } ?: since)
}

/**
 * Spike / regression alert (C4): at least [threshold] low ratings (1–2★) in the last [windowHours]
 * for one app, counting only reviews that arrived since the last notified sync (so one spike
 * alerts once). Counts only; the human decides what it means.
 */
object SpikeDetector {
    fun plan(projects: List<Project>, signals: List<Signal>, now: Long, since: Long, threshold: Int, windowHours: Int): List<PlannedNotification> {
        if (threshold <= 0 || windowHours <= 0) return emptyList()
        val from = now - windowHours * 3_600_000L
        val names = projects.associate { it.id to it.name }
        return signals.filter { (it.rating ?: 5) <= 2 && it.createdAt >= from }
            .groupBy { it.projectId }
            .filter { (_, l) -> l.size >= threshold && l.any { it.ingestedAt > since } }
            .toSortedMap()
            .map { (pid, l) ->
                val name = names[pid] ?: pid
                PlannedNotification(
                    projectId = "spike:$pid",
                    title = "▼ ${l.size} low ratings for $name",
                    text = "${l.size} reviews rated 1–2★ in the last $windowHours h. Open Pulse to see what they share.",
                    publicText = "${l.size} low ratings",
                    link = DeepLinks.INBOX,
                    count = l.size,
                )
            }
    }
}
