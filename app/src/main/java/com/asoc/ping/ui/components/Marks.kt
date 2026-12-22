package com.asoc.ping.ui.components

import com.asoc.ping.data.plan.FeedbackKind
import com.asoc.ping.data.plan.PlanSlot
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.SignalType

/** Colour never carries meaning alone: every state is glyph + word (+ luminance for severity). */
data class Mark(val glyph: String, val label: String)

object Marks {
    fun severity(s: Severity) = when (s) {
        Severity.CRITICAL -> Mark("◆", "Critical")
        Severity.HIGH -> Mark("◇", "High")
        Severity.MEDIUM -> Mark("▲", "Medium")
        Severity.LOW -> Mark("○", "Low")
    }

    /** Luminance step (alpha of the text colour): 100 / 80 / 60 / 40 %. */
    fun severityLuminance(s: Severity) = when (s) {
        Severity.CRITICAL -> 1.0f; Severity.HIGH -> 0.8f; Severity.MEDIUM -> 0.6f; Severity.LOW -> 0.4f
    }

    fun status(s: IncidentStatus) = when (s) {
        IncidentStatus.OPEN -> Mark("◯", "Open")
        IncidentStatus.ACKNOWLEDGED -> Mark("◐", "Acknowledged")
        IncidentStatus.RESOLVED -> Mark("✓", "Resolved")
        IncidentStatus.DISMISSED -> Mark("✕", "Dismissed")
        IncidentStatus.MERGED -> Mark("⇢", "Merged")
    }

    fun channel(t: SignalType) = when (t) {
        SignalType.PLAY_REVIEW -> Mark("★", "Play review")
        SignalType.GITHUB_ISSUE -> Mark("◉", "GitHub issue")
        SignalType.EMAIL -> Mark("✉", "Email")
        SignalType.MANUAL -> Mark("✎", "Manual")
    }

    fun kind(k: FeedbackKind) = when (k) {
        FeedbackKind.BUG -> Mark("⚑", "Bug")
        FeedbackKind.REQUEST -> Mark("✚", "Request")
        FeedbackKind.QUESTION -> Mark("?", "Question")
        FeedbackKind.PRAISE -> Mark("♥", "Praise")
    }

    /** Where an incident sits in the release plan; null = not planned. */
    fun slot(s: PlanSlot?) = when (s) {
        PlanSlot.NEXT -> Mark("▲", "Next release")
        PlanSlot.LATER -> Mark("▽", "Later")
        null -> Mark("·", "Not planned")
    }

    /** A linked GitHub issue's state as GitHub last reported it. */
    fun issueState(state: String?) = when (state) {
        "open" -> Mark("◉", "Open on GitHub")
        "closed" -> Mark("◎", "Closed on GitHub")
        else -> Mark("◌", "Not checked yet")
    }
}
