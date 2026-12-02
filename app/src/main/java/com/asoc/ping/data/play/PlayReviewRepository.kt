package com.asoc.ping.data.play

import com.asoc.ping.data.credentials.CredentialStore
import com.asoc.ping.data.db.dao.CheckpointDao
import com.asoc.ping.data.db.dao.GovernanceDao
import com.asoc.ping.data.db.entities.ReplyLogEntity
import com.asoc.ping.data.db.entities.PlayCheckpointEntity
import com.asoc.ping.domain.model.DEFAULT_PROJECT_ID
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.domain.repository.SignalRepository
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Orchestrates Play review ingestion: near-real-time polling via [PlayReviewsApiClient], plus
 * one-off historical backfill from a monthly report file parsed by [PlayMonthlyReportParser].
 * Both paths write through the same [SignalRepository] ingestion path, so clustering and export
 * see a unified signal stream regardless of origin.
 */
class PlayReviewRepository(
    private val apiClient: PlayReviewsApiClient,
    private val auth: PlayServiceAccountAuth,
    private val credentialStore: CredentialStore,
    private val checkpointDao: CheckpointDao,
    private val signalRepository: SignalRepository,
    private val governance: GovernanceDao,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Polls the recent-reviews API (last ~1 week) for [packageName]. */
    private val quota = QuotaGuard(governance, now)

    /** Play replies left today for [packageName] and the reset time (null when the window has not started). */
    suspend fun remainingReplies(packageName: String): Pair<Int, Long?> = quota.remainingPosts(packageName)

    suspend fun pollRecentReviews(packageName: String, projectId: String = DEFAULT_PROJECT_ID) {
        val keyJson = credentialStore.getPlayServiceAccountKeyJson()
            ?: throw IllegalStateException("No Play service-account key configured")
        val key = auth.parseKey(keyJson)

        quota.acquireGet(packageName)
        val lastSeen = checkpointDao.findPlayCheckpoint(packageName)?.lastSeenReviewSubmitMillis ?: 0L
        val reviews = withContext(io) { apiClient.fetchRecentReviews(packageName, key) }
        for (review in reviews) {
            val userComment = review.comments.firstNotNullOfOrNull { it.userComment } ?: continue
            val developerComment = review.comments.firstNotNullOfOrNull { it.developerComment }
            val modified = userComment.lastModified?.toEpochMillis() ?: Long.MAX_VALUE
            // Checkpoint skip: already-seen, unchanged reviews with no developer reply need no work.
            // (The API's one-week window overlaps the checkpoint on purpose, as a safety net.)
            if (modified <= lastSeen && developerComment == null) continue
            val signal = review.toSignal(packageName, userComment, projectId)
            signalRepository.ingestOrUpdate(signal)
            // Replies made outside the app (Play Console) show up here.
            if (developerComment != null && developerComment.text.isNotBlank()) {
                signalRepository.recordExistingReply(
                    signal.sourceKey, developerComment.text,
                    developerComment.lastModified?.toEpochMillis() ?: now(),
                )
            }
        }

        checkpointDao.upsertPlayCheckpoint(
            PlayCheckpointEntity(
                packageName = packageName,
                lastSeenReviewSubmitMillis = reviews.mapNotNull {
                    it.comments.firstNotNullOfOrNull { c -> c.userComment?.lastModified?.toEpochMillis() }
                }.maxOrNull() ?: (checkpointDao.findPlayCheckpoint(packageName)?.lastSeenReviewSubmitMillis ?: 0L),
                lastPollAt = now(),
                lastBackfillMonth = checkpointDao.findPlayCheckpoint(packageName)?.lastBackfillMonth,
            )
        )
    }

    /**
     * Backfills historical reviews from a Play Console monthly report export (UTF-16 CSV). The
     * report format does not carry the API's `reviewId`, so backfilled signals get a stable
     * synthetic sourceKey derived from (package, submit time, review text hash); such signals
     * cannot be replied to via the API (no reviewId), only viewed/clustered - see
     * [Signal.sourceKey] prefix `play-backfill:`.
     */
    suspend fun backfillFromMonthlyReport(input: InputStream, reportMonth: String, projectId: String = DEFAULT_PROJECT_ID) {
        val rows = PlayMonthlyReportParser.parse(input)
        for (row in rows) {
            val signal = row.toSignal().copy(projectId = projectId)
            signalRepository.ingestOrUpdate(signal)
        }
        val packageName = rows.firstOrNull()?.packageName ?: return
        val existing = checkpointDao.findPlayCheckpoint(packageName)
        checkpointDao.upsertPlayCheckpoint(
            PlayCheckpointEntity(
                packageName = packageName,
                lastSeenReviewSubmitMillis = existing?.lastSeenReviewSubmitMillis ?: 0L,
                lastPollAt = existing?.lastPollAt ?: now(),
                lastBackfillMonth = reportMonth,
            )
        )
    }

    /**
     * Sends a developer reply to a Play review. Must only be called after the human has
     * confirmed the exact reply text in the UI (see [Signal.replyState] transitions); this
     * function performs no retries and never runs on its own.
     *
     * @throws IllegalArgumentException if [sourceKey] is a backfill-sourced signal, which has no
     *   real `reviewId` to reply to (see [backfillFromMonthlyReport]).
     */
    suspend fun sendConfirmedReply(sourceKey: String, replyText: String) {
        if (replyText.isBlank()) throw ReplyRejectedException("Reply is empty")
        if (replyText.length > MAX_REPLY_CHARS) {
            throw ReplyRejectedException("Reply is ${replyText.length} characters; Play allows at most $MAX_REPLY_CHARS")
        }
        val reviewId = extractLiveReviewId(sourceKey)
            ?: throw IllegalArgumentException("Cannot reply to a backfill-sourced or malformed signal: $sourceKey")
        val packageName = extractPackageName(sourceKey)
        val keyJson = credentialStore.getPlayServiceAccountKeyJson()
            ?: throw IllegalStateException("No Play service-account key configured")
        val key = auth.parseKey(keyJson)

        quota.acquirePost(packageName) // blocks with a message; before any state change or log entry
        signalRepository.markReplyConfirmedSending(sourceKey)
        try {
            withContext(io) { apiClient.sendReply(packageName, reviewId, replyText, key) }
            signalRepository.markReplySent(sourceKey, now(), replyText)
            governance.insertReplyLog(ReplyLogEntity(signalSourceKey = sourceKey, textSent = replyText, sentAt = now(), outcome = "SENT", httpStatus = 200))
        } catch (e: Exception) {
            signalRepository.markReplyFailed(sourceKey)
            governance.insertReplyLog(
                ReplyLogEntity(
                    signalSourceKey = sourceKey, textSent = replyText, sentAt = now(), outcome = "FAILED",
                    httpStatus = (e as? PlayApiException)?.httpStatus,
                )
            )
            throw e
        }
    }

    private fun extractLiveReviewId(sourceKey: String): String? {
        if (!sourceKey.startsWith("play:")) return null
        val parts = sourceKey.split(":")
        return if (parts.size >= 3) parts.drop(2).joinToString(":") else null
    }

    private fun extractPackageName(sourceKey: String): String = sourceKey.split(":").getOrElse(1) { "" }

    private fun PlayReviewDto.toSignal(packageName: String, userComment: PlayUserCommentDto, projectId: String): Signal {
        val submitMillis = userComment.lastModified?.toEpochMillis() ?: now()
        return Signal(
            sourceKey = "play:$packageName:$reviewId",
            type = SignalType.PLAY_REVIEW,
            title = "${userComment.starRating ?: "?"}★ review",
            // The original is always the body; Google's translation (when asked for and different) sits beside it.
            body = userComment.originalText?.takeIf { it.isNotBlank() } ?: userComment.text,
            authorName = authorName,
            rating = userComment.starRating,
            createdAt = submitMillis,
            sourceUpdatedAt = submitMillis,
            ingestedAt = now(),
            metadataJson = buildJsonObject {
                put("device", userComment.device.orEmpty())
                put("appVersionName", userComment.appVersionName.orEmpty())
                put("lang", userComment.reviewerLanguage.orEmpty())
                val original = userComment.originalText?.takeIf { it.isNotBlank() }
                if (original != null && original != userComment.text && userComment.text.isNotBlank()) put("translation", userComment.text)
            }.toString(),
            projectId = projectId,
        )
    }

    private fun PlayMonthlyReportRow.toSignal(): Signal {
        val submitMillis = submitMillisSinceEpoch ?: 0L
        val stableSuffix = sha256("$packageName|$submitMillis|$reviewText").take(16)
        return Signal(
            sourceKey = "play-backfill:$packageName:$stableSuffix",
            type = SignalType.PLAY_REVIEW,
            title = reviewTitle ?: "${starRating ?: "?"}★ review",
            body = reviewText,
            authorName = null,
            rating = starRating,
            createdAt = submitMillis,
            sourceUpdatedAt = lastUpdateMillisSinceEpoch ?: submitMillis,
            ingestedAt = now(),
            metadataJson = buildJsonObject {
                put("device", device.orEmpty())
                put("appVersionName", appVersionName.orEmpty())
                put("source", "monthly-backfill")
            }.toString(),
        )
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val MAX_REPLY_CHARS = 350
    }
}
