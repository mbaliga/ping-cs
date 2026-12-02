package com.asoc.ping.ui.incident

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asoc.ping.ui.components.InfoText
import com.asoc.ping.ui.reply.SendOutcome
import com.asoc.ping.ui.reply.visibilityLine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateIssueScreen(vm: CreateIssueViewModel, onBack: () -> Unit) {
    val s by vm.ui.collectAsState()
    val c = com.asystemofcells.hyle.theme.LocalHyleColors.current
    Scaffold(topBar = { com.asoc.ping.ui.components.HyleTopBar("Create GitHub issue", onBack = onBack) }) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                !s.loaded -> Text("Loading…", color = c.textMid)
                s.incident == null -> Text("This incident no longer exists.", color = c.textMid)
                s.repos.isEmpty() -> InfoText("This project has no GitHub repo yet. Next: open the project and add one as owner/name, then come back.")
                else -> {
                    Text("Destination repo", style = MaterialTheme.typography.titleMedium, color = c.textHigh)
                    s.repos.forEach { r -> com.asystemofcells.hyle.cells.HyleChip(selected = r == s.repo, onClick = { vm.setRepo(r) }, label = r) }
                    com.asystemofcells.hyle.cells.HyleField(s.title, vm::setTitle, label = "Title", modifier = Modifier.fillMaxWidth())
                    com.asystemofcells.hyle.cells.HyleField(s.body, vm::setBody, label = "Description", singleLine = false, modifier = Modifier.fillMaxWidth())
                    InfoText("Review and mail text is not copied in. Add only what you want others to see.")
                    com.asystemofcells.hyle.cells.HyleButton(
                        if (s.checking) "Checking the repo…" else "Review & create…",
                        onClick = vm::requestCreate, enabled = s.title.isNotBlank() && !s.checking && !s.sending,
                    )
                    when (val o = s.outcome) {
                        is SendOutcome.Sent -> Column { Text("✓ Created.", style = MaterialTheme.typography.titleMedium, color = c.textHigh); o.url?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.textMid) } }
                        is SendOutcome.Failed -> Text("✕ Not created: ${o.message} Needs your attention. Review and confirm again to retry.", color = MaterialTheme.colorScheme.error)
                        null -> if (s.sending) Text("Creating…", color = c.textMid)
                    }
                }
            }
        }
    }
    s.pending?.let { o ->
        com.asoc.ping.ui.components.ReviewSheet(
            title = "Create this issue?",
            destination = o.destination,
            exactText = o.exactText,
            counter = null,
            visibility = visibilityLine(o),
            firstTime = true,
            confirmLabel = "Hold to create on GitHub",
            effect = "Create GitHub issue",
            onConfirm = vm::confirmAndCreate,
            onCancel = vm::cancel,
        )
    }
}
