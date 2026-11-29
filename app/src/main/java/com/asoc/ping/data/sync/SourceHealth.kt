package com.asoc.ping.data.sync

import com.asoc.ping.data.db.dao.SourceHealthDao
import com.asoc.ping.data.db.entities.SourceHealthEntity
import com.asoc.ping.data.github.GitHubPollException
import com.asoc.ping.data.mail.MailException
import com.asoc.ping.data.play.PlayApiException
import com.asoc.ping.data.play.PlayAuthException
import com.asoc.ping.data.play.QuotaExceededException
import java.io.IOException
import java.net.UnknownHostException

/** Stable keys for the `source_health` table. */
object SourceKeys {
    fun github(ownerRepo: String) = "github:$ownerRepo"
    fun play(pkg: String) = "play:$pkg"
    fun mail(mailboxId: String) = "mail:$mailboxId"
}

/** Turns a sync failure into one sentence a person can act on. */
object PlainErrors {
    fun describe(e: Throwable): String = when (e) {
        is GitHubPollException -> when (e.httpStatus) {
            401 -> "GitHub rejected the token. It may have expired or been revoked. Paste a new one in Settings."
            403 -> "GitHub refused access, or the rate limit was reached. Check the token can read issues on this repo, then try later."
            404 -> "GitHub cannot find this repo, or the token cannot see it. Check the name and the token's repository access."
            else -> e.httpStatus?.let { "GitHub answered with an error (HTTP $it). Try again later." } ?: (e.message ?: "GitHub request failed.")
        }
        is com.asoc.ping.data.github.GitHubWriteException -> e.message.orEmpty()
        is PlayApiException -> when (e.httpStatus) {
            401, 403 -> "Google Play refused the service account. Check it is invited in Play Console with access to reviews."
            404 -> "Google Play cannot find this package name."
            else -> e.httpStatus?.let { "Google Play answered with an error (HTTP $it). Try again later." } ?: (e.message ?: "Google Play request failed.")
        }
        is PlayAuthException -> "The Play service-account key could not be used. Re-import the key file in Settings."
        is QuotaExceededException -> "Paused to stay inside the Google Play quota. It will resume on its own."
        is MailException -> when {
            e.message.orEmpty().contains("login", true) -> "The mail server rejected the username or app password."
            e.message.orEmpty().contains("No credential", true) -> "No password saved for this mailbox. Add the app password in Settings."
            e.message.orEmpty().contains("folder", true) -> "The mail folder could not be opened. Check the folder name."
            else -> e.message ?: "Mail check failed."
        }
        is UnknownHostException -> "The server could not be found. Check the address and your connection."
        is IOException -> "Could not reach the server. Check your connection."
        else -> e.message ?: e::class.simpleName ?: "Unknown error"
    }
}

/** Writes sync outcomes to the `source_health` table. */
class SourceHealthRecorder(
    private val dao: SourceHealthDao,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun success(key: String) {
        val prior = dao.find(key)
        dao.upsert(SourceHealthEntity(key, now(), prior?.lastErrorAt, null))
    }

    suspend fun failure(key: String, plainMessage: String) {
        val prior = dao.find(key)
        dao.upsert(SourceHealthEntity(key, prior?.lastSuccessAt, now(), plainMessage))
    }

    suspend fun failure(key: String, e: Throwable) = failure(key, PlainErrors.describe(e))
}

/** What a Settings source row shows. State is glyph + word, never colour alone. */
data class HealthRow(val sourceKey: String, val glyph: String, val state: String, val lastSuccess: String, val error: String?)

object HealthFormat {
    fun row(e: SourceHealthEntity, now: Long): HealthRow {
        val failing = e.lastError != null
        return HealthRow(
            sourceKey = e.sourceKey,
            glyph = if (failing) "⚠" else "✓",
            state = if (failing) "Needs attention" else "Working",
            lastSuccess = e.lastSuccessAt?.let { "Last success ${ago(now - it)}" } ?: "Never succeeded yet",
            error = e.lastError,
        )
    }

    fun ago(ms: Long): String {
        val m = (ms / 60_000).coerceAtLeast(0)
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 60 * 24 -> "${m / 60} h ago"
            else -> "${m / (60 * 24)} d ago"
        }
    }
}
