package com.asoc.ping.ui.incident

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.asoc.ping.data.db.entities.SuggestionEntity
import com.asoc.ping.domain.ai.Provenance
import com.asoc.ping.domain.ai.SuggestionKind
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.ui.components.ChannelTag
import com.asoc.ping.ui.components.InfoText
import com.asoc.ping.ui.components.Marks
import com.asoc.ping.ui.components.ProvenanceBadge
import com.asoc.ping.ui.components.SeverityTag
import com.asoc.ping.ui.components.StatusTag
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncidentDetailScreen(
    viewModel: ThreadActions,
    onBack: () -> Unit,
    onOpenReply: (String) -> Unit,
    onCreateIssue: (String) -> Unit = {},
    onReplyAll: (String) -> Unit = {},
    onOpenIncident: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var picker by remember { mutableStateOf<String?>(null) } // "merge" | "recurring"
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    Scaffold(
        topBar = {
            com.asoc.ping.ui.components.HyleTopBar(state.incident?.title ?: "Incident", onBack = onBack)
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val incident = state.incident
        if (incident == null) {
            Text(if (state.isLoading) "Loading…" else "Incident not found", Modifier.padding(padding).padding(16.dp))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ContextStrip(state) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (incident.summary.isNotBlank()) Text(incident.summary, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { SeverityTag(incident.severity); StatusTag(incident.status) }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeverityMenu(incident.severity, viewModel::setSeverity)
                        StatusMenu(incident.status, viewModel::setStatus)
                    }
                    incident.isRecurringOf?.let { Text("↻ Recurring of $it", style = MaterialTheme.typography.bodySmall) }
                }
            }
            item { PlanPanel(state, viewModel) }
            item { SuggestionsPanel(state.suggestions, state.aiConfigured, state.busy, viewModel) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Escalate", style = MaterialTheme.typography.titleMedium)
                    com.asystemofcells.hyle.cells.HyleButton("Create GitHub issue…", onClick = { state.incident?.let { onCreateIssue(it.id) } }, secondary = true)
                    if (state.signals.count { it.replyState == com.asoc.ping.domain.model.ReplyState.NONE && com.asoc.ping.domain.model.ReplyChannels.of(it) != com.asoc.ping.domain.model.ReplyChannel.NONE } > 1) {
                        com.asystemofcells.hyle.cells.HyleButton("Reply to all open…", onClick = { state.incident?.let { onReplyAll(it.id) } }, secondary = true)
                    }
                    InfoText("Opens a draft you review and confirm. Nothing is posted until you do.")
                    Text("Organise", style = MaterialTheme.typography.titleMedium)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.asystemofcells.hyle.cells.HyleButton("Merge into…", onClick = { picker = "merge" }, enabled = state.others.isNotEmpty(), secondary = true)
                        com.asystemofcells.hyle.cells.HyleButton("Recurring of…", onClick = { picker = "recurring" }, enabled = state.others.isNotEmpty(), secondary = true)
                    }
                    InfoText("Merging is deterministic: the earliest incident survives and takes every signal. Only incidents in this project are offered.")
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Signals (${state.signals.size})", style = MaterialTheme.typography.titleMedium)
                    if (state.selectedForSplit.isNotEmpty()) {
                        com.asystemofcells.hyle.cells.HyleButton("Split out ${state.selectedForSplit.size}", onClick = { viewModel.splitOut { id -> if (id != null) onOpenIncident(id) } })
                    }
                }
                InfoText("Mark signals with Split to move them into their own incident.")
            }
            items(state.signals, key = { it.sourceKey }) { sg ->
                SignalCard(sg, sg.sourceKey in state.selectedForSplit, { viewModel.toggleSplit(sg.sourceKey) }, { onOpenReply(sg.sourceKey) })
            }
        }
    }

    picker?.let { mode ->
        IncidentPicker(
            title = if (mode == "merge") "Merge into which incident?" else "Recurring of which incident?",
            options = state.others,
            onDismiss = { picker = null },
            onPick = { id -> if (mode == "merge") viewModel.mergeWith(id) else viewModel.markRecurringOf(id); picker = null },
        )
    }
}

@Composable
private fun IncidentPicker(title: String, options: List<Incident>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    com.asystemofcells.hyle.cells.HyleFocusLens(visible = true, onDismiss = onDismiss) {
        com.asystemofcells.hyle.cells.HyleLensHeading(title)
        com.asystemofcells.hyle.cells.HyleField(q, { q = it }, label = "Search by title", singleLine = true, modifier = Modifier.fillMaxWidth())
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(options.filter { it.title.contains(q, ignoreCase = true) }.take(50), key = { it.id }) { inc ->
                com.asystemofcells.hyle.cells.HyleCard(onClick = { onPick(inc.id) }, modifier = Modifier.padding(vertical = 4.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(inc.title, maxLines = 2)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SeverityTag(inc.severity); StatusTag(inc.status) }
                    }
                }
            }
        }
        com.asystemofcells.hyle.cells.HyleLensActions { com.asystemofcells.hyle.cells.HyleButton("Cancel", onClick = onDismiss, secondary = true) }
    }
}

/**
 * The incident's plan (local only, nothing is sent): what kind of feedback it is, which release it goes
 * in, and the GitHub issue it's tracked in, with that issue's state as GitHub last reported it.
 */
@Composable
private fun PlanPanel(state: IncidentDetailUiState, vm: ThreadActions) {
    val incident = state.incident ?: return
    val plan = state.plan
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    var ref by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Plan", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            com.asoc.ping.data.plan.FeedbackKind.entries.forEach { k ->
                val m = Marks.kind(k)
                com.asystemofcells.hyle.cells.HyleChip(selected = plan.kind == k, onClick = { vm.setKind(if (plan.kind == k) null else k) }, label = "${m.glyph} ${m.label}")
            }
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(com.asoc.ping.data.plan.PlanSlot.NEXT, com.asoc.ping.data.plan.PlanSlot.LATER, null).forEach { slot ->
                val m = Marks.slot(slot)
                val label = if (slot == com.asoc.ping.data.plan.PlanSlot.NEXT && state.nextVersion.isNotBlank()) "${m.glyph} Next · ${state.nextVersion}" else "${m.glyph} ${m.label}"
                com.asystemofcells.hyle.cells.HyleChip(selected = plan.slot == slot, onClick = { vm.setSlot(slot) }, label = label)
            }
        }
        val issue = plan.issue
        if (issue != null) {
            val m = Marks.issueState(issue.state)
            Text("${m.glyph} ${issue.repo}#${issue.number} · ${m.label}", style = MaterialTheme.typography.bodyMedium)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.asystemofcells.hyle.cells.HyleButton("Open on GitHub", onClick = { runCatching { uri.openUri(issue.url) } }, secondary = true)
                com.asystemofcells.hyle.cells.HyleButton(if (state.checkingIssue) "Checking…" else "Check now", onClick = vm::refreshIssue, enabled = !state.checkingIssue, secondary = true)
                com.asystemofcells.hyle.cells.HyleButton("Unlink", onClick = vm::unlinkIssue, secondary = true)
            }
            if (issue.state == "closed" && (incident.status == IncidentStatus.OPEN || incident.status == IncidentStatus.ACKNOWLEDGED)) {
                Text("The issue is closed on GitHub, but this incident is still open.", style = MaterialTheme.typography.bodyMedium)
                com.asystemofcells.hyle.cells.HyleButton("Resolve incident", onClick = { vm.setStatus(IncidentStatus.RESOLVED) })
            }
        } else {
            com.asystemofcells.hyle.cells.HyleField(ref, { ref = it }, label = "Link an issue: owner/repo#12 or #12", singleLine = true, modifier = Modifier.fillMaxWidth())
            com.asystemofcells.hyle.cells.HyleButton("Link issue", onClick = { vm.linkIssue(ref); ref = "" }, enabled = ref.isNotBlank(), secondary = true)
        }
        InfoText("Only on this phone. Linking reads the issue's state from GitHub and never writes to it.")
    }
}

@Composable
private fun SuggestionsPanel(list: List<SuggestionEntity>, aiConfigured: Boolean, busy: Boolean, vm: ThreadActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Suggestions", style = MaterialTheme.typography.titleMedium)
        if (!aiConfigured) {
            InfoText("AI is off. Choose a model in Settings to get triage and merge suggestions. Nothing is ever applied without your tap.")
        } else {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.asystemofcells.hyle.cells.HyleButton(if (busy) "Working…" else "Run triage", onClick = vm::runTriage, enabled = !busy, secondary = true)
                com.asystemofcells.hyle.cells.HyleButton("Find duplicates", onClick = vm::runMergeSuggestions, enabled = !busy, secondary = true)
            }
            InfoText("A model proposes; you accept or reject. Each suggestion shows where it ran.")
        }
        list.filter { it.kind != SuggestionKind.DIGEST.name && it.kind != SuggestionKind.REPLY_DRAFT.name }.forEach { s ->
            com.asystemofcells.hyle.cells.HyleCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val o = runCatching { Json.parseToJsonElement(s.payloadJson).jsonObject }.getOrNull()
                    when (s.kind) {
                        SuggestionKind.TRIAGE.name -> {
                            val sev = o?.get("severity")?.jsonPrimitive?.content?.let { runCatching { Severity.valueOf(it) }.getOrNull() }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("Triage", style = MaterialTheme.typography.labelLarge); sev?.let { SeverityTag(it) } }
                            o?.get("title")?.jsonPrimitive?.content?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                            o?.get("summary")?.jsonPrimitive?.content?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            o?.get("reasons")?.jsonArray?.forEach { Text("• ${it.jsonPrimitive.content}", style = MaterialTheme.typography.bodySmall) }
                        }
                        SuggestionKind.MERGE.name -> {
                            Text("Merge — likely the same issue", style = MaterialTheme.typography.labelLarge)
                            Text(o?.get("reason")?.jsonPrimitive?.content.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                            Text(o?.get("incidentIds")?.jsonArray?.joinToString(" + ") { it.jsonPrimitive.content }.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    ProvenanceBadge(Provenance.parse(s.provenance), s.model)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.asystemofcells.hyle.cells.HyleButton("Accept", onClick = { vm.accept(s.id) })
                        com.asystemofcells.hyle.cells.HyleButton("Reject", onClick = { vm.reject(s.id) }, secondary = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalCard(signal: Signal, selected: Boolean, onToggle: () -> Unit, onReply: () -> Unit) {
    val context = LocalContext.current
    com.asystemofcells.hyle.cells.HyleCard {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.asystemofcells.hyle.cells.HyleChip(selected = selected, onClick = onToggle, label = if (selected) "✓ Split" else "Split")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ChannelTag(signal.type)
                Text(ReplyChannels.origin(signal), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                com.asoc.ping.domain.reports.ReportSummary.lines(signal.metadataJson)?.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                ReplyChannels.of(signal).let { ch -> Text("${ch.glyph} ${ch.label}", style = MaterialTheme.typography.labelSmall) }
                Text(signal.title, style = MaterialTheme.typography.titleMedium)
                Text(signal.body, style = MaterialTheme.typography.bodyMedium, maxLines = 6)
                signal.rating?.let { Text("Rating: $it/5", style = MaterialTheme.typography.bodySmall) }
                if (signal.type == SignalType.PLAY_REVIEW) {
                    val edited = signal.editedAt != null && signal.repliedAt != null && signal.editedAt > signal.repliedAt
                    Text(
                        "Reply: ${signal.replyState.name.lowercase().replace('_', ' ')}" + if (edited) " · review edited after your reply" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!signal.sourceKey.startsWith("play-backfill:")) {
                        com.asystemofcells.hyle.cells.HyleButton(if (signal.replyState == com.asoc.ping.domain.model.ReplyState.SENT) "Edit reply" else "Reply", onClick = onReply)
                    } else InfoText("Imported from a report: no review id, so it can't be replied to from here.")
                }
                if (signal.type == SignalType.EMAIL) {
                    com.asystemofcells.hyle.cells.HyleButton("Reply by email…", onClick = onReply, secondary = true)
                } else if (signal.type == SignalType.GITHUB_ISSUE && ReplyChannels.of(signal) == ReplyChannel.GITHUB_COMMENT) {
                    com.asystemofcells.hyle.cells.HyleButton(if (signal.replyState == com.asoc.ping.domain.model.ReplyState.SENT) "Comment again…" else "Comment…", onClick = onReply, secondary = true)
                }
            }
        }
    }
}

@Composable
private fun SeverityMenu(current: Severity, onSelected: (Severity) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        com.asystemofcells.hyle.cells.HyleButton("Severity", onClick = { expanded = true }, secondary = true)
        com.asystemofcells.hyle.component.HyleContextMenu(
            expanded = expanded, onDismissRequest = { expanded = false },
            items = Severity.entries.reversed().map { sev ->
                val m = Marks.severity(sev)
                com.asystemofcells.hyle.component.HyleContextMenuItem(sev.name, "${m.glyph} ${m.label}" + if (sev == current) "  (current)" else "")
            },
            onItemClick = { id -> onSelected(Severity.valueOf(id)); expanded = false },
        )
    }
}

@Composable
private fun StatusMenu(current: IncidentStatus, onSelected: (IncidentStatus) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        com.asystemofcells.hyle.cells.HyleButton("Status", onClick = { expanded = true }, secondary = true)
        com.asystemofcells.hyle.component.HyleContextMenu(
            expanded = expanded, onDismissRequest = { expanded = false },
            items = IncidentStatus.entries.filter { it != IncidentStatus.MERGED }.map { st ->
                val m = Marks.status(st)
                com.asystemofcells.hyle.component.HyleContextMenuItem(st.name, "${m.glyph} ${m.label}" + if (st == current) "  (current)" else "")
            },
            onItemClick = { id -> onSelected(IncidentStatus.valueOf(id)); expanded = false },
        )
    }
}

/**
 * The Thread's context strip (04-ROOMS-UX §4): app · the cluster mark (its sources and size) · version
 * and device when a recognised report carries them · the language when a review declares one.
 */
@Composable
private fun ContextStrip(state: IncidentDetailUiState) {
    val incident = state.incident ?: return
    val c = com.asystemofcells.hyle.theme.LocalHyleColors.current
    com.asystemofcells.hyle.cells.HyleCard {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            com.asoc.ping.ui.components.ClusterMark(incident.id, state.signals.map { it.type })
            Text(state.projectName ?: incident.projectId, style = MaterialTheme.typography.labelLarge, color = c.textMid)
        }
        val size = state.signals.size
        if (size > 1) Text("One of $size saying the same thing", style = MaterialTheme.typography.bodySmall, color = c.textMid)
        state.signals.firstNotNullOfOrNull { com.asoc.ping.domain.reports.ReportSummary.lines(it.metadataJson)?.firstOrNull() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = c.textMid)
        }
        state.signals.firstNotNullOfOrNull { s ->
            runCatching { kotlinx.serialization.json.Json.parseToJsonElement(s.metadataJson ?: return@runCatching null).let { j -> (j as kotlinx.serialization.json.JsonObject)["lang"]?.toString()?.trim('"') } }.getOrNull()?.takeIf { it.isNotBlank() }
        }?.let { Text("Language: $it", style = MaterialTheme.typography.bodySmall, color = c.textMid) }
    }
}
