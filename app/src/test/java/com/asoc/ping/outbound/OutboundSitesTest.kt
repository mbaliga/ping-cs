package com.asoc.ping.outbound

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Hard rule 1 (amended, brief §3): exactly three outbound sites reach a user or a public tracker, each a
 * single function, each reached only from a confirmed send. Email is never sent by Ping. Replaces
 * the old one-site SingleSendSiteTest.
 */
class OutboundSitesTest {
    private val main = File("src/main/java")
    private val kt = main.walkTopDown().filter { it.extension == "kt" }.toList()

    private fun filesWith(re: Regex) = kt.filter { re.containsMatchIn(it.readText()) }.map { it.name }.sorted()
    private fun count(re: Regex, file: String) = re.findAll(kt.first { it.name == file }.readText()).count()

    @Test fun `the outbound site set is exactly three, each defined once`() {
        val sites = mapOf(
            "sendReply" to "PlayReviewsApiClient.kt",
            "postComment" to "GitHubWriteClient.kt",
            "createIssue" to "GitHubWriteClient.kt",
        )
        assertEquals(3, sites.size)
        sites.forEach { (fn, file) ->
            assertEquals("$fn is defined once", listOf(file), filesWith(Regex("""\bfun $fn\(""")))
        }
    }

    @Test fun `each site function is called only from its repository`() {
        assertEquals(listOf("PlayReviewRepository.kt"), filesWith(Regex("""\.sendReply\(""")))
        assertEquals(listOf("GitHubReplyRepository.kt"), filesWith(Regex("""\.postComment\(""")))
        assertEquals(listOf("GitHubReplyRepository.kt"), filesWith(Regex("""\.createIssue\(""")))
    }

    @Test fun `repository sends are called only from ReplySender`() {
        assertEquals(listOf("ReplySender.kt"), filesWith(Regex("""\.sendConfirmedReply\(""")))
        assertEquals(listOf("ReplySender.kt"), filesWith(Regex("""\.sendConfirmedComment\(""")))
        assertEquals(listOf("ReplySender.kt"), filesWith(Regex("""\.createConfirmedIssue\(""")))
    }

    @Test fun `ReplySender confirmAndSend is reached only from the two confirm methods`() {
        assertEquals(listOf("CreateIssueViewModel.kt", "ReplyViewModel.kt"), filesWith(Regex("""sender\.confirmAndSend\(""")))
        assertEquals(1, count(Regex("""\bfun confirmAndSend\("""), "ReplyViewModel.kt"))
        assertEquals(1, count(Regex("""\bfun confirmAndCreate\("""), "CreateIssueViewModel.kt"))
        assertEquals(1, count(Regex("""sender\.confirmAndSend\("""), "ReplyViewModel.kt"))
        assertEquals(1, count(Regex("""sender\.confirmAndSend\("""), "CreateIssueViewModel.kt"))
    }

    @Test fun `screens never touch a sender or a repository send, only view-model methods`() {
        val screens = kt.filter { it.name.endsWith("Screen.kt") || it.name.endsWith("Screens.kt") }
        screens.forEach {
            val t = it.readText()
            assertFalse("${it.name} must not call senders", Regex("""ReplySender|sendConfirmed|createConfirmedIssue|GitHubWriteClient""").containsMatchIn(t))
        }
    }

    @Test fun `HTTP write calls exist only in the three sites and known non-content calls`() {
        val writeCall = Regex("""(?<!tmp)\.(post|put|patch|delete)\(""") // `tmp.delete()` is a local temp file (PollHealth), not HTTP
        val found = kt.associate { it.name to writeCall.findAll(it.readText()).count() }.filterValues { it > 0 }
        val expected = mapOf(
            // the three outbound sites
            "PlayReviewsApiClient.kt" to 1, "GitHubWriteClient.kt" to 1, // GitHubWriteClient.write() serves postComment and createIssue
            // not outbound content: OAuth token exchanges and the user-triggered AI provider calls
            "GmailApiClient.kt" to 2, "PlayServiceAccountAuth.kt" to 1, "Providers.kt" to 2,
        )
        assertEquals(expected, found)
    }

    @Test fun `no code path sends email`() {
        assertEquals(emptyList<String>(), filesWith(Regex("""(?i)smtp|javax\.mail|Transport\.send""")))
        // The mail hand-off intent is built in exactly one screen; ACTION_SEND is only file sharing.
        assertEquals(listOf("ReplyScreen.kt"), filesWith(Regex("""ACTION_SENDTO""")))
        assertEquals(listOf("Diagnostics.kt", "ProjectsViewModel.kt"), filesWith(Regex("""Intent\.ACTION_SEND\b(?!TO)""")))
    }
}
