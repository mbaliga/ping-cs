package com.asoc.ping.domain.reports

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class ReportKind(val label: String) {
    CRASH("Crash report"),
    FEEDBACK("Feedback"),
    DIAGNOSTICS("Diagnostics report"),
}

/**
 * A structured report one of the owner's own apps produced and a user shared by mail. [fields] holds
 * the kind-specific values: crash = exception, exceptionClass, message, thread, topFrame;
 * feedback = feature, message, facts; diagnostics = profile, verdict, counts, findings.
 * [anchor] is the deterministic clustering key (crashes only): equal anchors mean the same crash.
 */
data class RecognisedReport(
    val kind: ReportKind,
    val app: String,
    val packageName: String?,
    val version: String?,
    val device: String?,
    val fields: Map<String, String>,
    val anchor: String?,
    /** The text was cut short (no trace / no end marker); what was readable is still extracted. */
    val truncated: Boolean,
) {
    /** Signal title for the incident list. */
    val title: String
        get() = when (kind) {
            ReportKind.CRASH -> "Crash · $app ${fields["exception"].orEmpty()}" + (fields["topFrame"]?.let { " in ${shortFrame(it)}" } ?: "")
            ReportKind.FEEDBACK -> "Feedback · $app: ${fields["feature"].orEmpty()}"
            ReportKind.DIAGNOSTICS -> "Diagnostics · $app ${fields["profile"].orEmpty()}: ${fields["verdict"].orEmpty()}"
        }

    fun toJson(): JsonObject = buildJsonObject {
        put("kind", kind.name)
        put("app", app)
        packageName?.let { put("package", it) }
        version?.let { put("version", it) }
        device?.let { put("device", it) }
        anchor?.let { put("anchor", it) }
        put("truncated", truncated)
        put("fields", JsonObject(fields.mapValues { JsonPrimitive(it.value) }))
    }

    private fun shortFrame(f: String) = f.split(".").takeLast(2).joinToString(".")
}

/**
 * Recognises the three report formats the constellation produces (crash-recovery `render`, the
 * `:feedback` draft, diagnostics `diag/2` Markdown) inside a mail subject + body. Pure and
 * deterministic. Tolerates quoting (`> `), forwarding wrappers, and truncation. Anything else
 * returns null and stays plain mail. Formats: shared-libraries `specs/crash-report-format.md`,
 * `specs/feedback-draft.md`, `docs/DIAGNOSTICS_MODULE_SPEC.md`.
 */
object ReportRecognisers {
    fun recognise(subject: String, body: String): RecognisedReport? {
        val lines = body.lines().map { it.replace("\r", "").replace(Regex("""^(\s*>)+\s?"""), "").trimEnd() }
        return crash(lines) ?: diagnostics(lines) ?: feedback(lines)
    }

    // ---- crash

    private val crashHeader = Regex("""^=== Crash report [—-] (.+?) ===$""")
    private val systemPrefixes = listOf("java.", "javax.", "android.", "androidx.", "kotlin.", "kotlinx.", "dalvik.", "libcore.", "sun.", "com.android.", "org.jetbrains.")

    private fun crash(lines: List<String>): RecognisedReport? {
        val start = lines.indexOfFirst { crashHeader.matches(it.trim()) }
        if (start < 0) return null
        val label = crashHeader.find(lines[start].trim())!!.groupValues[1]
        if (label.endsWith("— PREVIEW") || label.endsWith("- PREVIEW")) return null // never a real crash

        fun value(prefix: String): String? =
            lines.drop(start + 1).take(60).firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)?.trim()?.takeIf { it.isNotEmpty() }

        val excType = value("Error:") ?: return null
        val message = value("Message:")?.takeIf { it != "(none)" }
        val thread = value("Thread:")
        val pkg = value("Package:")?.takeIf { it != "?" }
        val appLine = Regex("""^App:\s+(.+?)\s+(\S+)\s+\((\S+)\)\s*$""").find(lines.drop(start + 1).take(60).firstOrNull { it.startsWith("App:") }.orEmpty())
        val app = appLine?.groupValues?.get(1) ?: label
        val version = appLine?.let { m -> m.groupValues[2].takeIf { it != "?" }?.let { v -> v + (m.groupValues[3].takeIf { it != "?" }?.let { c -> " ($c)" } ?: "") } }
        val device = value("Device:")

        // The trace is whatever follows the key block: first non-key line is `fqn.Exception: msg`.
        val keyed = setOf("Error:", "Message:", "Thread:", "When:", "App:", "Package:", "Source:", "Device:", "Memory:", "What happened:", "Generated on-device")
        val after = lines.drop(start + 1).dropWhile { l -> l.isBlank() || keyed.any { l.startsWith(it) } }
        val excLine = after.firstOrNull { it.isNotBlank() && !it.trimStart().startsWith("at ") }
        val excClass = excLine?.let { Regex("""^([A-Za-z_][\w$.]*)""").find(it)?.groupValues?.get(1) } ?: excType
        val frames = after.mapNotNull { Regex("""^\s*at\s+([^\s(]+)\(""").find(it)?.groupValues?.get(1) }
        val top = frames.firstOrNull { f -> pkg != null && f.startsWith(pkg) } ?: frames.firstOrNull { f -> systemPrefixes.none { f.startsWith(it) } }
        val anchor = top?.let { "crash|${pkg ?: app}|$excClass|$it" }

        return RecognisedReport(
            kind = ReportKind.CRASH, app = app, packageName = pkg, version = version, device = device,
            fields = buildMap {
                put("exception", excType); put("exceptionClass", excClass)
                message?.let { put("message", it) }; thread?.let { put("thread", it) }; top?.let { put("topFrame", it) }
            },
            anchor = anchor,
            truncated = frames.isEmpty(),
        )
    }

    // ---- feedback

    private val feedbackHeader = Regex("""^(.+) (\S+) — feedback on: (.+)$""")

    private fun feedback(lines: List<String>): RecognisedReport? {
        val start = lines.indexOfFirst { feedbackHeader.matches(it.trim()) }
        if (start < 0) return null
        val m = feedbackHeader.find(lines[start].trim())!!
        val (app, version, feature) = m.destructured
        val rest = lines.drop(start + 1)
        val detailsAt = rest.indexOfFirst { it.trim() == "Included details:" }
        val msgLines = (if (detailsAt >= 0) rest.take(detailsAt) else rest).takeWhile { !it.startsWith("-- ") && !it.startsWith("Sent from") }
        val message = msgLines.joinToString("\n").trim()
        val facts = if (detailsAt >= 0) rest.drop(detailsAt + 1).takeWhile { it.startsWith("- ") }.mapNotNull { l ->
            l.removePrefix("- ").split(": ", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
        } else emptyList()
        val device = facts.firstOrNull { it.first.equals("Device", true) }?.second
            ?: facts.firstOrNull { it.first.equals("Android version", true) }?.second?.let { "Android $it" }
        return RecognisedReport(
            kind = ReportKind.FEEDBACK, app = app, packageName = null, version = version, device = device,
            fields = buildMap {
                put("feature", feature); put("message", message.take(600))
                if (facts.isNotEmpty()) put("facts", facts.joinToString("; ") { "${it.first}: ${it.second}" })
            },
            anchor = null,
            truncated = message.isEmpty(),
        )
    }

    // ---- diagnostics (diag/2)

    private fun diagnostics(lines: List<String>): RecognisedReport? {
        val hasSchema = lines.any { it.contains("diag:schema=diag/") }
        val heading = lines.firstNotNullOfOrNull { Regex("""^#\s+Diagnostics report\s+[—-]\s+(.+?)\s+\(`([^`]+)`\s+profile\)""").find(it.trim()) }
        if (!hasSchema && heading == null) return null
        val app0 = heading?.groupValues?.get(1) ?: "unknown app"
        val profile = heading?.groupValues?.get(2)
            ?: lines.firstNotNullOfOrNull { Regex("""\*\*Profile:\s*`([^`]+)`""").find(it) }?.groupValues?.get(1) ?: "?"
        val overall = lines.firstNotNullOfOrNull { Regex("""\*\*Overall:\s*\S*\s*(PASS|FAIL|WARN)\*\*\s*—\s*(\d+) fail, (\d+) warn, (\d+) pass(?:, (\d+) not evaluated)?""").find(it) }
        val verdict = overall?.groupValues?.get(1) ?: "UNKNOWN"
        val appLine = lines.firstNotNullOfOrNull { Regex("""\*\*App\*\*\s+`([^`]+)`\s+(\S+)\s+\((\S+)\)""").find(it) }
        val pkg = appLine?.groupValues?.get(1)
        val version = appLine?.let { it.groupValues[2] + " (${it.groupValues[3]})" }
        val deviceLine = lines.firstNotNullOfOrNull { Regex("""\*\*Device\*\*\s+(.+)""").find(it) }?.groupValues?.get(1)
        val device = deviceLine?.split(" · ")?.let { parts -> parts.firstOrNull() + (parts.firstOrNull { it.startsWith("Android") }?.let { ", $it" } ?: "") }

        val findings = lines.mapNotNull { l ->
            if (!l.trimStart().startsWith("|")) return@mapNotNull null
            val cells = l.trim().trim('|').split("|").map { it.trim() }
            val last = cells.lastOrNull().orEmpty()
            val sev = when { last.contains("FAIL") -> "FAIL"; last.contains("WARN") -> "WARN"; else -> return@mapNotNull null }
            sev to (cells.getOrNull(0).orEmpty() + (cells.getOrNull(1)?.takeIf { cells.size >= 3 }?.let { " = $it" } ?: ""))
        }.sortedBy { if (it.first == "FAIL") 0 else 1 }
        return RecognisedReport(
            kind = ReportKind.DIAGNOSTICS, app = app0, packageName = pkg, version = version, device = device,
            fields = buildMap {
                put("profile", profile); put("verdict", verdict)
                overall?.let { put("counts", "${it.groupValues[2]} fail, ${it.groupValues[3]} warn, ${it.groupValues[4]} pass") }
                if (findings.isNotEmpty()) put("findings", findings.take(10).joinToString("; ") { "${it.first} ${it.second}" })
            },
            anchor = null,
            truncated = lines.none { it.contains("diag:section=end") },
        )
    }
}

/** Reads back what mail ingest stored in a signal's metadata, for display. */
object ReportSummary {
    /** Lines for the incident view, or null when the signal is not a recognised report. */
    fun lines(metadataJson: String?): List<String>? {
        val r = runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(metadataJson ?: return null).let { it as JsonObject }["report"] as? JsonObject
        }.getOrNull() ?: return null
        fun str(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.content
        val kind = runCatching { ReportKind.valueOf(str(r, "kind").orEmpty()) }.getOrNull() ?: return null
        val f = r["fields"] as? JsonObject ?: JsonObject(emptyMap())
        val head = "${kind.label} · ${str(r, "app").orEmpty()}" + (str(r, "version")?.let { " $it" } ?: "") + (str(r, "device")?.let { " · $it" } ?: "")
        val detail = when (kind) {
            ReportKind.CRASH -> listOfNotNull(str(f, "exception")?.let { e -> "Exception: $e" + (str(f, "message")?.let { ": $it" } ?: "") }, str(f, "topFrame")?.let { "Top app frame: $it" })
            ReportKind.FEEDBACK -> listOfNotNull(str(f, "feature")?.let { "Feature: $it" }, str(f, "message")?.takeIf { it.isNotBlank() }?.let { "“${it.take(200)}”" })
            ReportKind.DIAGNOSTICS -> listOfNotNull(
                "Profile ${str(f, "profile").orEmpty()}: ${str(f, "verdict").orEmpty()}" + (str(f, "counts")?.let { " ($it)" } ?: ""),
                str(f, "findings")?.let { "Findings: $it" },
            )
        }
        val note = if ((r["truncated"] as? JsonPrimitive)?.content == "true") listOf("◐ Cut short: some fields could not be read.") else emptyList()
        return listOf(head) + detail + note
    }
}
