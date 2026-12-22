package com.asoc.ping.data.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class GitHubRepoDto(
    @SerialName("full_name") val fullName: String,
    @SerialName("private") val isPrivate: Boolean = false,
    @SerialName("has_issues") val hasIssues: Boolean = true,
)

@Serializable
data class GitHubIssueStateDto(val state: String)

/**
 * Lists the repositories a token can see, so first-run can offer a list instead of free typing.
 * Doubles as the token check: a 401 here means the token is wrong.
 */
class GitHubRepoClient(
    private val http: OkHttpClient,
    private val baseUrl: String = "https://api.github.com",
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Blocking; call on the IO dispatcher. Throws [GitHubPollException] with the HTTP status on failure. */
    fun listRepos(token: String): List<GitHubRepoDto> {
        val out = mutableListOf<GitHubRepoDto>()
        for (page in 1..MAX_PAGES) {
            val url = "$baseUrl/user/repos".toHttpUrl().newBuilder()
                .addQueryParameter("sort", "pushed")
                .addQueryParameter("per_page", "100")
                .addQueryParameter("page", page.toString())
                .build()
            val req = Request.Builder().url(url)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("Authorization", "Bearer $token")
                .build()
            val (items, hasNext) = http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw GitHubPollException("GitHub repo list failed: HTTP ${r.code}", r.code)
                val body = r.body?.string().orEmpty()
                val list = if (body.isBlank()) emptyList() else json.decodeFromString<List<GitHubRepoDto>>(body)
                list to (list.isNotEmpty() && r.header("Link").orEmpty().contains("rel=\"next\""))
            }
            out += items.filter { it.hasIssues }
            if (!hasNext) break
        }
        return out
    }

    /**
     * Read-only: the state of one issue ("open" or "closed"), for issues linked to incidents. A GET,
     * never a write; [token] may be null for public repositories. Blocking; call on the IO dispatcher.
     */
    fun issueState(repo: String, number: Int, token: String?): String {
        val req = Request.Builder().url("$baseUrl/repos/$repo/issues/$number")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .apply { token?.takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") } }
            .build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw GitHubPollException("GitHub issue $repo#$number: HTTP ${r.code}", r.code)
            json.decodeFromString<GitHubIssueStateDto>(r.body?.string().orEmpty()).state
        }
    }

    companion object { const val MAX_PAGES = 5 }
}
