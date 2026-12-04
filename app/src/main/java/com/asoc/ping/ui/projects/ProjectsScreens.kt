package com.asoc.ping.ui.projects

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.asoc.ping.data.export.IssuesManifestExporter
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.ui.components.InfoText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(vm: ProjectDetailActions, onBack: () -> Unit, initialMonth: String = java.time.YearMonth.now().toString()) {
    val ctx = LocalContext.current
    val project by vm.project.collectAsState()
    val sources by vm.sources.collectAsState()
    val status by vm.status.collectAsState()
    var kind by remember { mutableStateOf(SourceKind.GITHUB_REPO) }
    var value by remember { mutableStateOf("") }
    var month by remember { mutableStateOf(initialMonth) }
    var auto by remember { mutableStateOf(vm.autoTriage()) }
    val releases by vm.releases.collectAsState()
    val quota by vm.quota.collectAsState()
    androidx.compose.runtime.LaunchedEffect(sources) { vm.refreshQuota() }
    var closing by remember { mutableStateOf<com.asoc.ping.data.macros.Release?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(IssuesManifestExporter.MIME_TYPE)) { it?.let(vm::exportTo) }
    val backfillLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.backfill(ctx, u, month) } }

    Scaffold(topBar = { com.asoc.ping.ui.components.HyleTopBar(project?.name ?: "Project", onBack = onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Sources", style = MaterialTheme.typography.titleMedium)
                InfoText("Reviews, issues and mail from these sources are grouped into this project's incidents.")
            }
            if (sources.isEmpty()) item { InfoText("No sources yet. Next: add a GitHub repo (owner/name), a Play package, or a mail filter below.") }
            items(sources, key = { it.id }) { s ->
                com.asystemofcells.hyle.cells.HyleCard {
                    Row(Modifier.padding(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(when (s.kind) { SourceKind.GITHUB_REPO -> "◉ GitHub repo"; SourceKind.PLAY_PACKAGE -> "★ Play package"; SourceKind.MAILBOX_FILTER -> "✉ Mail filter" }, style = MaterialTheme.typography.labelMedium)
                            Text(s.value, style = MaterialTheme.typography.bodyMedium)
                        }
                        com.asystemofcells.hyle.cells.HyleSwitch(checked = s.enabled, onCheckedChange = { vm.toggle(s) })
                        com.asystemofcells.hyle.cells.HyleButton("Remove", onClick = { vm.remove(s) }, secondary = true)
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.asystemofcells.hyle.cells.HyleChip(selected = kind == SourceKind.GITHUB_REPO, onClick = { kind = SourceKind.GITHUB_REPO }, label = "◉ GitHub")
                        com.asystemofcells.hyle.cells.HyleChip(selected = kind == SourceKind.PLAY_PACKAGE, onClick = { kind = SourceKind.PLAY_PACKAGE }, label = "★ Play")
                        com.asystemofcells.hyle.cells.HyleChip(selected = kind == SourceKind.MAILBOX_FILTER, onClick = { kind = SourceKind.MAILBOX_FILTER }, label = "✉ Mail")
                    }
                    com.asystemofcells.hyle.cells.HyleField(
                        value, { value = it }, singleLine = kind != SourceKind.MAILBOX_FILTER, modifier = Modifier.fillMaxWidth(),
                        label = when (kind) { SourceKind.GITHUB_REPO -> "owner/repo"; SourceKind.PLAY_PACKAGE -> "com.example.app"; SourceKind.MAILBOX_FILTER -> "Mail filter" },
                    )
                    if (kind == SourceKind.MAILBOX_FILTER) InfoText("e.g. subject contains \"[Fotoz]\" OR to:fotoz@example.com — also from:, body contains. Unmatched mail goes to Inbox.")
                    com.asystemofcells.hyle.cells.HyleButton("Add source", onClick = { vm.addSource(kind, value); value = "" }, enabled = value.isNotBlank())
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("AI", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        com.asystemofcells.hyle.cells.HyleSwitch(checked = auto, onCheckedChange = { auto = it; vm.setAutoTriage(it) })
                        Text("Suggest triage after each sync")
                    }
                    InfoText("Only writes pending suggestions for you to accept. Nothing changes without your tap.")
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Play history", style = MaterialTheme.typography.titleMedium)
                    com.asystemofcells.hyle.cells.HyleField(month, { month = it }, label = "Report month (YYYY-MM)", singleLine = true)
                    com.asystemofcells.hyle.cells.HyleButton("Import monthly review CSV…", onClick = { backfillLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/vnd.ms-excel", "*/*")) }, secondary = true)
                    InfoText("Play only exposes about a week of reviews through its API. Download a monthly review report from Play Console and import it here.")
                }
            }
            if (quota.isNotEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Play reply quota", style = MaterialTheme.typography.titleMedium)
                    quota.forEach { (pkg, q) ->
                        val reset = q.second?.let { " · resets ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it))}" }.orEmpty()
                        Text("★ $pkg · ${q.first} replies left today$reset", style = MaterialTheme.typography.bodyMedium)
                    }
                    InfoText("Ping stops before Google's daily limit and says so; nothing is dropped silently.")
                }
            }
            item { ReleasesSection(releases, onAdd = vm::addRelease, onDelete = vm::deleteRelease, onClose = { closing = it }) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.asystemofcells.hyle.cells.HyleButton("Save file…", onClick = { exportLauncher.launch(IssuesManifestExporter.SUGGESTED_FILE_NAME) })
                        com.asystemofcells.hyle.cells.HyleButton("Share to Fonebrew", onClick = { vm.share(ctx) }, secondary = true)
                    }
                    InfoText("Writes issues-manifest.v1.json for ${project?.externalId ?: "this project"}. Nothing is exported unless you tap. Unchanged data exports identical bytes.")
                    com.asystemofcells.hyle.cells.HyleButton("Sync all now", onClick = { vm.syncNow() }, secondary = true)
                }
            }
            status?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            item { com.asystemofcells.hyle.cells.HyleButton("Archive project", onClick = { vm.archive(onBack) }, secondary = true) }
        }
    }
    closing?.let { r -> CloseWithReleaseDialog(vm, r, onDismiss = { closing = null }) }
}

@Composable
private fun ReleasesSection(
    releases: List<com.asoc.ping.data.macros.Release>,
    onAdd: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onClose: (com.asoc.ping.data.macros.Release) -> Unit,
) {
    var version by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Releases", style = MaterialTheme.typography.titleMedium)
        releases.forEach { r ->
            com.asystemofcells.hyle.cells.HyleCard {
                Text(r.version, style = MaterialTheme.typography.titleMedium)
                if (r.notes.isNotBlank()) Text(r.notes, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    com.asystemofcells.hyle.cells.HyleButton("Close incidents…", onClick = { onClose(r) })
                    com.asystemofcells.hyle.cells.HyleButton("Remove", onClick = { onDelete(r.version) }, secondary = true)
                }
            }
        }
        com.asystemofcells.hyle.cells.HyleField(version, { version = it }, label = "Version, e.g. 1.2.1", modifier = Modifier.fillMaxWidth())
        com.asystemofcells.hyle.cells.HyleField(notes, { notes = it }, label = "What changed (fills {changelog})", singleLine = false, modifier = Modifier.fillMaxWidth())
        com.asystemofcells.hyle.cells.HyleButton("Add release", onClick = { onAdd(version, notes); version = ""; notes = "" }, enabled = version.isNotBlank())
        InfoText("A release fills {version} and {changelog} in macros, and can close the incidents it fixes.")
    }
}

/** "Which incidents does this release close?" (J4): pick, preview, then resolve and draft. Nothing is sent. */
@Composable
private fun CloseWithReleaseDialog(vm: ProjectDetailActions, release: com.asoc.ping.data.macros.Release, onDismiss: () -> Unit) {
    val open by vm.openIncidents.collectAsState()
    val macros by vm.macros.collectAsState()
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var template by remember { mutableStateOf(macros.firstOrNull { it.body.contains("{version}") }?.body ?: "Fixed in {app} {version}: {changelog}") }
    var preview by remember { mutableStateOf<com.asoc.ping.data.macros.ClosePlan?>(null) }
    androidx.compose.runtime.LaunchedEffect(chosen, template) { preview = vm.previewClose(release, chosen, template) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Close with ${release.version}") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Text("Which incidents does it fix?", style = MaterialTheme.typography.labelLarge) }
                if (open.isEmpty()) item { Text("No open incidents in this project.") }
                items(open.size) { i ->
                    val inc = open[i]
                    com.asystemofcells.hyle.cells.HyleChip(selected = inc.id in chosen, onClick = { chosen = if (inc.id in chosen) chosen - inc.id else chosen + inc.id }, label = (if (inc.id in chosen) "✓ " else "") + inc.title)
                }
                item { com.asystemofcells.hyle.cells.HyleField(template, { template = it }, label = "Reply drafted for each unanswered signal", singleLine = false, modifier = Modifier.fillMaxWidth()) }
                preview?.let { p ->
                    item { Text("Resolves ${p.resolve.size} incident(s); drafts ${p.drafts.count { it.second.unresolved.isEmpty() }} reply(ies). Drafts are not sent.", style = MaterialTheme.typography.bodySmall) }
                    p.drafts.firstOrNull()?.let { (_, r) -> item { Text("Example: ${r.text}", style = MaterialTheme.typography.bodySmall) } }
                }
            }
        },
        confirmButton = { com.asystemofcells.hyle.cells.HyleButton("Resolve and draft", onClick = { vm.closeWithRelease(release, chosen, template); onDismiss() }, enabled = chosen.isNotEmpty()) },
        dismissButton = { com.asystemofcells.hyle.cells.HyleButton("Cancel", onClick = onDismiss, secondary = true) },
    )
}
