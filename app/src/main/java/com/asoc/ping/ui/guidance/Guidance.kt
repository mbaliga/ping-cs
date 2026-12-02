package com.asoc.ping.ui.guidance

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The Guidance dial (03-ARCHETYPES-AND-JOURNEYS §1): how much Ping explains. Guide shows every gloss
 * and the AI suggestion expanded; Work is the default; Expert collapses explanations behind ⓘ and the
 * suggestion behind a tap, putting the signal itself first.
 */
enum class Guidance(val label: String, val glyph: String, val description: String) {
    GUIDE("Guide", "◎", "Explain as I go"),
    WORK("Work", "◐", "Explain once, then get out of the way"),
    EXPERT("Expert", "●", "Signal first; explanations behind ⓘ"),
    ;

    val explanationsInline get() = this != EXPERT
    val suggestionExpanded get() = this != EXPERT

    companion object {
        fun parse(s: String?) = entries.firstOrNull { it.name == s } ?: WORK
    }
}

val LocalGuidance = staticCompositionLocalOf { Guidance.WORK }
