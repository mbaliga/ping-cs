package com.asoc.ping.ui.rooms

import com.asoc.ping.data.db.entities.ReplyLogEntity
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal

/** Reply-state marks (04-ROOMS-UX §6): glyph + word, never colour alone. */
enum class ReplyMark(val glyph: String, val label: String) {
    DRAFT("◌", "Draft"),
    SENT("●", "Sent"),
    HANDED_OFF("✉", "Handed to mail app"),
    CREATED("◉", "Issue created"),
    FAILED("✕", "Not sent"),
}

data class ReplyItem(
    val key: String,
    val mark: ReplyMark,
    val title: String,
    val text: String,
    val at: Long,
    /** The signal to open (null for an issue created from an incident). */
    val sourceKey: String?,
    val incidentId: String?,
    val destination: String?,
    val httpStatus: Int?,
)

data class Replies(val drafts: List<ReplyItem>, val sent: List<ReplyItem>, val failed: List<ReplyItem>)

/**
 * The east room: drafts not yet sent, the append-only log of what left the phone (sends, issue
 * creations, mail hand-offs), and failures that still need the human.
 */
object RepliesModel {
    fun build(signals: List<Signal>, log: List<ReplyLogEntity>): Replies {
        val byKey = signals.associateBy { it.sourceKey }
        val drafts = signals
            .filter { it.replyState == ReplyState.DRAFTED && !it.replyDraft.isNullOrBlank() }
            .sortedByDescending { it.sourceUpdatedAt }
            .map { ReplyItem("draft:${it.sourceKey}", ReplyMark.DRAFT, it.title, it.replyDraft.orEmpty(), it.sourceUpdatedAt, it.sourceKey, it.incidentId, null, null) }
        val sent = log.filter { it.outcome == "SENT" || it.outcome == "HANDED_OFF" }.sortedByDescending { it.sentAt }.map { e ->
            val incident = e.signalSourceKey.removePrefix("incident:").takeIf { e.signalSourceKey.startsWith("incident:") }
            val mark = when { incident != null -> ReplyMark.CREATED; e.outcome == "HANDED_OFF" -> ReplyMark.HANDED_OFF; else -> ReplyMark.SENT }
            val title = if (incident != null) e.textSent.lineSequence().firstOrNull().orEmpty() else byKey[e.signalSourceKey]?.title ?: e.signalSourceKey
            val text = if (incident != null) e.textSent.substringAfter("\n\n", "") else e.textSent
            ReplyItem("log:${e.id}", mark, title, text, e.sentAt, e.signalSourceKey.takeIf { incident == null }, incident ?: byKey[e.signalSourceKey]?.incidentId, e.destination, e.httpStatus)
        }
        val lastFailure = log.filter { it.outcome == "FAILED" }.groupBy { it.signalSourceKey }.mapValues { (_, l) -> l.maxBy { it.sentAt } }
        val failed = signals.filter { it.replyState == ReplyState.FAILED }.sortedByDescending { lastFailure[it.sourceKey]?.sentAt ?: it.sourceUpdatedAt }.map { s ->
            val f = lastFailure[s.sourceKey]
            ReplyItem("failed:${s.sourceKey}", ReplyMark.FAILED, s.title, f?.textSent ?: s.replyDraft.orEmpty(), f?.sentAt ?: s.sourceUpdatedAt, s.sourceKey, s.incidentId, f?.destination, f?.httpStatus)
        }
        return Replies(drafts, sent, failed)
    }
}
