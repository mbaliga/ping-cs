package com.asoc.ping.data.macros

import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal

/** What "close with release" will do, shown to the human before they tap it. */
data class ClosePlan(val resolve: List<Incident>, val drafts: List<Pair<Signal, Resolved>>)

/**
 * "Which incidents does this release close?" (J4). Marks the chosen incidents resolved and writes a
 * DRAFT reply (never a send) for every unanswered answerable signal in them, from the template with
 * the release's version and changelog filled in. Each draft is then sent, or not, one by one.
 */
object ReleaseClose {
    fun plan(chosen: List<Incident>, signals: List<Signal>, release: Release?, template: String, appName: String?): ClosePlan {
        val ids = chosen.filter { it.status == IncidentStatus.OPEN || it.status == IncidentStatus.ACKNOWLEDGED }.map { it.id }.toSet()
        val drafts = signals
            .filter { it.incidentId in ids && it.replyState == ReplyState.NONE && ReplyChannels.of(it) != ReplyChannel.NONE }
            .sortedBy { it.createdAt }
            .map { it to Macros.resolve(template, Macros.varsFor(it, appName, release)) }
        return ClosePlan(chosen.filter { it.id in ids }, drafts)
    }
}
