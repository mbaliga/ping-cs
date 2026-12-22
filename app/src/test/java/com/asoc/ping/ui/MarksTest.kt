package com.asoc.ping.ui

import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.ui.components.Marks
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Colour never carries meaning alone: every state has its own glyph AND a word. */
class MarksTest {
    @Test fun `every severity, status and channel has a distinct glyph and a non-blank label`() {
        val sev = Severity.entries.map { Marks.severity(it) }
        val st = IncidentStatus.entries.map { Marks.status(it) }
        val ch = SignalType.entries.map { Marks.channel(it) }
        for (group in listOf(sev, st, ch)) {
            assertTrue(group.all { it.glyph.isNotBlank() && it.label.isNotBlank() })
            assertEquals(group.size, group.map { it.glyph }.toSet().size)
            assertEquals(group.size, group.map { it.label }.toSet().size)
        }
        assertEquals(listOf("◆", "◇", "▲", "○"), listOf(Severity.CRITICAL, Severity.HIGH, Severity.MEDIUM, Severity.LOW).map { Marks.severity(it).glyph })
        assertEquals(listOf(1.0f, 0.8f, 0.6f, 0.4f), listOf(Severity.CRITICAL, Severity.HIGH, Severity.MEDIUM, Severity.LOW).map { Marks.severityLuminance(it) })
    }

    @Test fun `ui sources render severity and status only through the Tag composables or Marks (never raw enum names or colour)`() {
        val offenders = File("src/main/java/com/asoc/ping/ui").walkTopDown().filter { it.extension == "kt" && it.name != "Tags.kt" && it.name != "Marks.kt" }
            .filter { f -> Regex("""Text\("\$\{[a-z.]*\.(severity|status)\}""").containsMatchIn(f.readText()) }.map { it.name }.toList()
        assertTrue("raw enum text in: $offenders", offenders.isEmpty())
    }

    @Test fun `no single-colour state - UI never maps severity or status to Color directly`() {
        val bad = File("src/main/java/com/asoc/ping/ui").walkTopDown().filter { it.extension == "kt" }
            .filter { Regex("""Severity\.\w+\s*->\s*Color\(""").containsMatchIn(it.readText()) || Regex("""IncidentStatus\.\w+\s*->\s*Color\(""").containsMatchIn(it.readText()) }.toList()
        assertTrue(bad.toString(), bad.isEmpty())
    }

    /** C5: every mark family added since (rooms, connection, reply state, fit, reply channel, guidance) carries glyph + word too. */
    @Test fun `every newer mark family has a distinct glyph and a word`() {
        val families: Map<String, List<Pair<String, String>>> = mapOf(
            "room" to com.asoc.ping.ui.rooms.Room.entries.map { it.glyph to it.label },
            "source" to com.asoc.ping.ui.rooms.SourceMark.entries.map { it.glyph to it.label },
            "reply" to com.asoc.ping.ui.rooms.ReplyMark.entries.map { it.glyph to it.label },
            "fit" to com.asoc.ping.data.ai.FitMark.entries.map { it.glyph to it.label },
            "channel" to com.asoc.ping.domain.model.ReplyChannel.entries.map { it.glyph to it.label },
            "guidance" to com.asoc.ping.ui.guidance.Guidance.entries.map { it.glyph to it.label },
            "kind" to com.asoc.ping.data.plan.FeedbackKind.entries.map { Marks.kind(it).let { m -> m.glyph to m.label } },
            "slot" to (com.asoc.ping.data.plan.PlanSlot.entries + listOf(null)).map { Marks.slot(it).let { m -> m.glyph to m.label } },
            "issue" to listOf("open", "closed", null).map { Marks.issueState(it).let { m -> m.glyph to m.label } },
        )
        for ((name, marks) in families) {
            assertTrue(name, marks.all { (g, l) -> g.isNotBlank() && l.isNotBlank() })
            assertEquals("$name glyphs must differ", marks.size, marks.map { it.first }.toSet().size)
            assertEquals("$name words must differ", marks.size, marks.map { it.second }.toSet().size)
        }
    }

    /** C5: hold-to-send names its effect for TalkBack, and every review sheet confirms through it. */
    @Test fun `every confirm sheet uses hold-to-confirm with a spoken effect`() {
        val ui = File("src/main/java/com/asoc/ping/ui").walkTopDown().filter { it.extension == "kt" }.toList()
        val sheets = ui.filter { it.readText().contains("ReviewSheet(") && it.name != "ReviewSheet.kt" }
        assertEquals(setOf("ReplyScreen.kt", "CreateIssueScreen.kt"), sheets.map { it.name }.toSet())
        sheets.forEach { assertTrue(it.name, Regex("""effect = """).containsMatchIn(it.readText())) }
        assertTrue(ui.first { it.name == "HoldToConfirm.kt" }.readText().contains("hold to confirm"))
        // No send button outside the sheet: the old AlertDialog confirm is gone.
        assertTrue(ui.filter { it.readText().contains("confirmAndSend") || it.readText().contains("confirmAndCreate") }
            .filter { it.name.endsWith("Screen.kt") }.all { f -> !Regex("""AlertDialog\(""").containsMatchIn(f.readText()) || f.name == "ProjectsScreens.kt" })
    }
}
