package com.asoc.ping.ui.rooms

import com.asoc.ping.data.db.entities.SourceHealthEntity
import com.asoc.ping.data.sync.SourceKeys
import com.asoc.ping.domain.model.Project
import com.asoc.ping.domain.model.ProjectSource
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.ReplyState
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SourceKind

/** Connection marks (04-ROOMS-UX §6): ✓ working · ✕ needs attention · ◌ not checked yet. */
enum class SourceMark(val glyph: String, val label: String) {
    WORKING("✓", "Working"),
    FAILING("✕", "Needs attention"),
    UNCHECKED("◌", "Not checked yet"),
    ROUTING("⇢", "Mail filter"),
}

data class SourceRow(val kind: SourceKind, val value: String, val mark: SourceMark, val error: String?)

data class ProjectRow(val project: Project, val sources: List<SourceRow>, val unanswered: Int)

object ProjectRows {
    fun build(projects: List<Project>, sources: List<ProjectSource>, health: List<SourceHealthEntity>, signals: List<Signal>): List<ProjectRow> {
        val h = health.associateBy { it.sourceKey }
        val unanswered = signals
            .filter { ReplyChannels.of(it) != ReplyChannel.NONE && it.replyState == ReplyState.NONE }
            .groupingBy { it.projectId }.eachCount()
        return projects.map { p ->
            val rows = sources.filter { it.projectId == p.id && it.enabled }.map { s ->
                val key = when (s.kind) {
                    SourceKind.GITHUB_REPO -> SourceKeys.github(s.value)
                    SourceKind.PLAY_PACKAGE -> SourceKeys.play(s.value)
                    SourceKind.MAILBOX_FILTER -> null
                }
                val e = key?.let { h[it] }
                val mark = when {
                    key == null -> SourceMark.ROUTING
                    e == null -> SourceMark.UNCHECKED
                    e.lastError != null -> SourceMark.FAILING
                    else -> SourceMark.WORKING
                }
                SourceRow(s.kind, s.value, mark, e?.lastError)
            }
            ProjectRow(p, rows, unanswered[p.id] ?: 0)
        }
    }
}
