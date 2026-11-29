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
    Scaffold(topBar = {
        TopAppBar(title = { Text("Create GitHub issue") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                !s.loaded -> Text("Loading…")
                s.incident == null -> Text("This incident no longer exists.")
                s.repos.isEmpty() -> InfoText("This project has no GitHub repo yet. Next: open the project and add one as owner/name, then come back.")
                else -> {
                    Text("Destination repo", style = MaterialTheme.typography.titleMedium)
                    s.repos.forEach { r -> FilterChip(selected = r == s.repo, onClick = { vm.setRepo(r) }, label = { Text(r) }) }
                    OutlinedTextField(s.title, vm::setTitle, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(s.body, vm::setBody, label = { Text("Description") }, minLines = 6, modifier = Modifier.fillMaxWidth())
                    InfoText("Review and mail text is not copied in. Add only what you want others to see.")
                    Button(onClick = vm::requestCreate, enabled = s.title.isNotBlank() && !s.checking && !s.sending) {
                        Text(if (s.checking) "Checking the repo…" else "Review & create…")
                    }
                    when (val o = s.outcome) {
                        is SendOutcome.Sent -> Column { Text("✓ Created.", style = MaterialTheme.typography.titleMedium); o.url?.let { Text(it, style = MaterialTheme.typography.bodySmall) } }
                        is SendOutcome.Failed -> Text("✕ Not created: ${o.message} Needs your attention. Review and confirm again to retry.", color = MaterialTheme.colorScheme.error)
                        null -> if (s.sending) Text("Creating…")
                    }
                }
            }
        }
    }
    s.pending?.let { o ->
        AlertDialog(
            onDismissRequest = vm::cancel,
            title = { Text("Create this issue?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Goes to: ${o.destination}", style = MaterialTheme.typography.labelLarge)
                    Text("Exact text that will be posted:", style = MaterialTheme.typography.labelLarge)
                    Text("“${o.exactText}”")
                    InfoText(visibilityLine(o))
                }
            },
            confirmButton = { Button(onClick = vm::confirmAndCreate) { Text("Create on GitHub") } },
            dismissButton = { TextButton(onClick = vm::cancel) { Text("Cancel") } },
        )
    }
}
