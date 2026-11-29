package com.asoc.ping.ui.reply

import com.asoc.ping.data.github.GitHubReplyRepository
import com.asoc.ping.data.github.GithubIssueRef
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.data.sync.PlainErrors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/** What the confirm dialog shows and exactly what is sent if the human confirms. */
sealed interface Outbound {
    val destination: String
    val exactText: String
    /** True/null: shown with a "this will be public" line. False: a private repo. */
    val isPublic: Boolean?
}

data class PlayReply(val sourceKey: String, val text: String) : Outbound {
    override val destination get() = "Google Play review reply"
    override val exactText get() = text
    override val isPublic: Boolean? get() = true
}

data class GithubComment(val ref: GithubIssueRef, val sourceKey: String, val text: String, val repoPublic: Boolean?) : Outbound {
    override val destination get() = "GitHub issue ${ref.key.removePrefix("github:")}"
    override val exactText get() = text
    override val isPublic get() = repoPublic
}

data class GithubIssue(val incidentId: String, val owner: String, val repo: String, val title: String, val body: String, val repoPublic: Boolean?) : Outbound {
    override val destination get() = "New GitHub issue in $owner/$repo"
    override val exactText get() = "$title\n\n$body"
    override val isPublic get() = repoPublic
}

sealed interface SendOutcome {
    data class Sent(val where: String, val url: String?) : SendOutcome
    data class Failed(val message: String) : SendOutcome
}

/**
 * Holds at most one pending action. [request] only stores it (no side effect); [confirm] takes it
 * out atomically and runs exactly that object once. A second [confirm] finds nothing, so nothing is
 * ever retried or re-sent without a fresh [request] and a fresh human confirmation.
 */
class ConfirmGate<A : Any> {
    private val _pending = MutableStateFlow<A?>(null)
    val pending: StateFlow<A?> = _pending.asStateFlow()

    fun request(action: A) { _pending.value = action }
    fun cancel() { _pending.value = null }

    suspend fun <R> confirm(run: suspend (A) -> R): R? {
        val action = _pending.getAndUpdate { null } ?: return null
        return run(action)
    }
}

/**
 * The only place the three outbound sends are invoked (brief §3): Play review reply, GitHub issue
 * comment, GitHub issue creation. Reached only from `ReplyViewModel.confirmAndSend` and
 * `CreateIssueViewModel.confirmAndCreate`; `OutboundSitesTest` enforces it. Email is not here:
 * Ping hands email off to the user's mail app and never sends it.
 */
class ReplySender(
    private val play: PlayReviewRepository,
    private val github: GitHubReplyRepository,
) {
    private val gate = ConfirmGate<Outbound>()
    val pending: StateFlow<Outbound?> = gate.pending

    fun request(o: Outbound) = gate.request(o)
    fun cancel() = gate.cancel()

    /** Sends the pending action, if there is one, exactly as shown. Returns null when nothing was confirmed. */
    suspend fun confirmAndSend(): SendOutcome? = gate.confirm { o ->
        try {
            when (o) {
                is PlayReply -> { play.sendConfirmedReply(o.sourceKey, o.text); SendOutcome.Sent("Google Play", null) }
                is GithubComment -> github.sendConfirmedComment(o.sourceKey, o.text).let { SendOutcome.Sent(o.destination, it.htmlUrl.ifBlank { null }) }
                is GithubIssue -> github.createConfirmedIssue(o.incidentId, o.owner, o.repo, o.title, o.body).let { SendOutcome.Sent(o.destination, it.htmlUrl.ifBlank { null }) }
            }
        } catch (e: Exception) {
            SendOutcome.Failed(PlainErrors.describe(e))
        }
    }
}
