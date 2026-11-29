package com.asoc.ping.data.github

import com.asoc.ping.data.db.dao.GovernanceDao
import com.asoc.ping.data.db.entities.ReplyLogEntity
import com.asoc.ping.domain.repository.SignalRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** `github:owner/repo#12` parsed. */
data class GithubIssueRef(val owner: String, val repo: String, val number: Int) {
    val repoFullName get() = "$owner/$repo"
    val key get() = "github:$owner/$repo#$number"

    companion object {
        fun parse(sourceKey: String): GithubIssueRef? {
            val m = Regex("""^github:([\w.-]+)/([\w.-]+)#(\d+)$""").find(sourceKey) ?: return null
            return GithubIssueRef(m.groupValues[1], m.groupValues[2], m.groupValues[3].toInt())
        }
    }
}

/**
 * Sends the two GitHub writes. Both functions here are reachable only from a confirmed send
 * (`ReplySender.confirmAndSend`, enforced by `OutboundSitesTest`). Every attempt writes one
 * append-only reply-log row; a failure leaves the signal FAILED and nothing retries on its own.
 */
class GitHubReplyRepository(
    private val client: GitHubWriteClient,
    private val signals: SignalRepository,
    private val governance: GovernanceDao,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun sendConfirmedComment(sourceKey: String, text: String): GitHubPosted {
        if (text.isBlank()) throw GitHubWriteException("The comment is empty.", null)
        if (text.length > MAX_COMMENT_CHARS) throw GitHubWriteException("The comment is ${text.length} characters; GitHub allows at most $MAX_COMMENT_CHARS.", null)
        val ref = GithubIssueRef.parse(sourceKey) ?: throw GitHubWriteException("This signal is not a GitHub issue, so it cannot be commented on.", null)
        signals.markReplyConfirmedSending(sourceKey)
        return try {
            val posted = withContext(io) { client.postComment(ref.owner, ref.repo, ref.number, text) }
            signals.markReplySent(sourceKey, now(), text)
            governance.insertReplyLog(ReplyLogEntity(signalSourceKey = sourceKey, textSent = text, sentAt = now(), outcome = "SENT", httpStatus = 201, destination = posted.htmlUrl.ifBlank { ref.key }))
            posted
        } catch (e: Exception) {
            signals.markReplyFailed(sourceKey)
            governance.insertReplyLog(ReplyLogEntity(signalSourceKey = sourceKey, textSent = text, sentAt = now(), outcome = "FAILED", httpStatus = (e as? GitHubWriteException)?.httpStatus, destination = ref.key))
            throw e
        }
    }

    suspend fun createConfirmedIssue(incidentId: String, owner: String, repo: String, title: String, body: String): GitHubPosted {
        if (title.isBlank()) throw GitHubWriteException("The issue needs a title.", null)
        val logKey = "incident:$incidentId"
        val logText = "$title\n\n$body"
        return try {
            val posted = withContext(io) { client.createIssue(owner, repo, title.trim(), body) }
            governance.insertReplyLog(ReplyLogEntity(signalSourceKey = logKey, textSent = logText, sentAt = now(), outcome = "SENT", httpStatus = 201, destination = posted.htmlUrl.ifBlank { "github:$owner/$repo" }))
            posted
        } catch (e: Exception) {
            governance.insertReplyLog(ReplyLogEntity(signalSourceKey = logKey, textSent = logText, sentAt = now(), outcome = "FAILED", httpStatus = (e as? GitHubWriteException)?.httpStatus, destination = "github:$owner/$repo"))
            throw e
        }
    }

    companion object { const val MAX_COMMENT_CHARS = 65_536 }
}
