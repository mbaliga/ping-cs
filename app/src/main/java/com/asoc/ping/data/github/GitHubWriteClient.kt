package com.asoc.ping.data.github

import java.text.DateFormat
import java.util.Date
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

data class GitHubPosted(val htmlUrl: String, val number: Int?)

/** A failed GitHub write. [message] is already in plain words and safe to show. */
class GitHubWriteException(message: String, val httpStatus: Int?, val rateLimited: Boolean = false) : Exception(message)

/**
 * The two public GitHub write endpoints Ping has (brief §3): add an issue comment, create an issue.
 * Both are blocking and must be reached only through [GitHubReplyRepository], which is reached
 * only from a confirmed send. Each call is made once; there is no retry here or anywhere above.
 */
class GitHubWriteClient(
    private val http: OkHttpClient,
    private val tokenProvider: () -> String?,
    private val baseUrl: String = "https://api.github.com",
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()

    fun postComment(owner: String, repo: String, issueNumber: Int, body: String): GitHubPosted {
        val payload = buildJsonObject { put("body", body) }.toString()
        return write("$baseUrl/repos/$owner/$repo/issues/$issueNumber/comments", payload, "$owner/$repo")
    }

    fun createIssue(owner: String, repo: String, title: String, body: String): GitHubPosted {
        val payload = buildJsonObject { put("title", title); put("body", body) }.toString()
        return write("$baseUrl/repos/$owner/$repo/issues", payload, "$owner/$repo")
    }

    /** Read-only: is the repo public? Null when it cannot be told (callers then warn as if public). */
    fun isPublic(owner: String, repo: String): Boolean? = try {
        val req = base("$baseUrl/repos/$owner/$repo").get().build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) null
            else json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject["private"]?.jsonPrimitive?.content?.let { it != "true" }
        }
    } catch (e: Exception) { null }

    private fun base(url: String): Request.Builder {
        val b = Request.Builder().url(url.toHttpUrl())
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        tokenProvider()?.let { b.header("Authorization", "Bearer $it") }
        return b
    }

    private fun write(url: String, payload: String, repoName: String): GitHubPosted {
        if (tokenProvider().isNullOrBlank()) throw GitHubWriteException("No GitHub token is saved. Add one in Settings.", null)
        val req = base(url).post(payload.toRequestBody(jsonType)).build()
        return http.newCall(req).execute().use { r ->
            if (r.code != 201) throw failure(r, repoName)
            val obj = json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject
            GitHubPosted(obj["html_url"]?.jsonPrimitive?.content.orEmpty(), obj["number"]?.jsonPrimitive?.content?.toIntOrNull())
        }
    }

    private fun failure(r: Response, repoName: String): GitHubWriteException {
        val detail = runCatching { json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()
        val rateLimited = (r.code == 403 || r.code == 429) &&
            (r.header("X-RateLimit-Remaining") == "0" || r.header("Retry-After") != null || detail.orEmpty().contains("rate limit", true))
        val msg = when {
            rateLimited -> {
                val reset = r.header("X-RateLimit-Reset")?.toLongOrNull()?.let { " Try again after ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it * 1000))}." }
                    ?: r.header("Retry-After")?.let { " Try again in $it seconds." }.orEmpty()
                "GitHub rate limit reached.$reset"
            }
            r.code == 401 -> "GitHub rejected the token. It may have expired or been revoked. Paste a new one in Settings."
            r.code == 403 -> "GitHub refused the write. The token needs Issues: Read and write on $repoName."
            r.code == 404 -> "GitHub cannot find $repoName (or the issue), or the token cannot write there."
            r.code == 410 -> "That issue has been deleted or issues are turned off for $repoName."
            r.code == 422 -> "GitHub refused the text${detail?.let { ": $it" }.orEmpty()}. Nothing was posted."
            else -> "GitHub answered with an error (HTTP ${r.code}). Nothing was confirmed as posted."
        }
        return GitHubWriteException(msg, r.code, rateLimited)
    }
}
