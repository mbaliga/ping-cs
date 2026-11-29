package com.asoc.ping.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** How a person can be answered where they wrote. Glyph + label, never colour alone. */
enum class ReplyChannel(val glyph: String, val label: String) {
    PLAY("★", "Reply on Google Play (public)"),
    GITHUB_COMMENT("◉", "Comment on the GitHub issue"),
    EMAIL_HANDOFF("✉", "Reply by email: opens your mail app"),
    NONE("–", "No reply channel"),
}

object ReplyChannels {
    fun of(s: Signal): ReplyChannel = when (s.type) {
        SignalType.PLAY_REVIEW -> if (s.sourceKey.startsWith("play:")) ReplyChannel.PLAY else ReplyChannel.NONE // backfill rows have no review id
        SignalType.GITHUB_ISSUE -> if (com.asoc.ping.data.github.GithubIssueRef.parse(s.sourceKey) != null) ReplyChannel.GITHUB_COMMENT else ReplyChannel.NONE
        SignalType.EMAIL -> ReplyChannel.EMAIL_HANDOFF
        SignalType.MANUAL -> ReplyChannel.NONE
    }

    /** Where the signal came from, in words: `Play review · com.x`, `GitHub issue · o/r#12`, `Email · name@x`. */
    fun origin(s: Signal): String = when (s.type) {
        SignalType.PLAY_REVIEW -> "Play review" + (s.sourceKey.split(":").getOrNull(1)?.takeIf { it.isNotBlank() && s.sourceKey.startsWith("play:") }?.let { " · $it" } ?: " · imported report")
        SignalType.GITHUB_ISSUE -> "GitHub issue" + (com.asoc.ping.data.github.GithubIssueRef.parse(s.sourceKey)?.let { " · ${it.repoFullName}#${it.number}" } ?: "")
        SignalType.EMAIL -> "Email" + (MailHandoff.address(s)?.let { " · $it" } ?: "")
        SignalType.MANUAL -> "Added by hand"
    }
}

/**
 * Builds the mail-app hand-off for an email signal. Ping never sends mail: this only produces what
 * the user's own mail app is opened with. `In-Reply-To` rides in the mailto query; whether a given
 * mail app keeps it is NEEDS-DEVICE-VALIDATION.
 */
object MailHandoff {
    data class Draft(val to: String, val subject: String, val inReplyTo: String?, val body: String) {
        val mailtoUri: String
            get() = buildString {
                append("mailto:").append(enc(to))
                append("?subject=").append(enc(subject))
                append("&body=").append(enc(body))
                if (inReplyTo != null) append("&In-Reply-To=").append(enc(inReplyTo))
            }
    }

    fun build(s: Signal, body: String): Draft {
        val subject = if (s.title.startsWith("Re:", ignoreCase = true)) s.title else "Re: ${s.title}"
        return Draft(address(s).orEmpty(), subject, lastMessageId(s), body)
    }

    /** `Name <a@b>` or `a@b` -> `a@b`. */
    fun address(s: Signal): String? {
        val raw = meta(s, "from")?.takeIf { it.isNotBlank() } ?: s.authorName ?: return null
        return Regex("<([^>]+)>").find(raw)?.groupValues?.get(1) ?: raw.trim().takeIf { it.isNotEmpty() }
    }

    private fun lastMessageId(s: Signal): String? {
        val arr = runCatching { Json.parseToJsonElement(s.metadataJson ?: return null).jsonObject["messageIds"] as? kotlinx.serialization.json.JsonArray }.getOrNull() ?: return null
        val id = arr.lastOrNull()?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (id.startsWith("<")) id else "<$id>"
    }

    private fun meta(s: Signal, k: String): String? =
        runCatching { Json.parseToJsonElement(s.metadataJson ?: return null).jsonObject[k]?.jsonPrimitive?.content }.getOrNull()

    private fun enc(v: String) = java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20")
}
