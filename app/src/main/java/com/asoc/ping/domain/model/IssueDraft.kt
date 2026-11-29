package com.asoc.ping.domain.model

/**
 * Pre-fills "Create issue from incident". Deliberately leaves out review/mail text, authors and
 * addresses: the issue may be public, and the human can add anything else in the confirm step.
 */
object IssueDraft {
    fun title(incident: Incident) = incident.title.trim()

    fun body(incident: Incident, signals: List<Signal>): String = buildString {
        if (incident.summary.isNotBlank()) append(incident.summary.trim()).append("\n\n")
        append("Severity: ").append(incident.severity.name.lowercase()).append('\n')
        val counts = signals.groupBy { it.type }.map { (t, l) -> "${l.size} ${ReplyChannels.origin(l.first()).substringBefore(" ·").lowercase().let { if (t == SignalType.MANUAL) "manual note" else it }}" }
        if (counts.isNotEmpty()) append("Signals: ").append(counts.joinToString(", ")).append('\n')
        signals.filter { it.type == SignalType.GITHUB_ISSUE }.mapNotNull { com.asoc.ping.data.github.GithubIssueRef.parse(it.sourceKey) }.takeIf { it.isNotEmpty() }?.let { refs ->
            append("Related: ").append(refs.joinToString(", ") { "${it.repoFullName}#${it.number}" }).append('\n')
        }
        append("\nRaised from Ping (incident ").append(incident.id).append(").")
    }.trim()
}
