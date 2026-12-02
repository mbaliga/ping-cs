package com.asoc.ping.ui.firstrun

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.asoc.ping.data.sync.HealthFormat
import com.asoc.ping.ui.components.InfoText

/** Guided first run: project, GitHub, support mailbox, first sync. Every step except the project can be skipped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstRunScreen(vm: FirstRunViewModel, onDone: () -> Unit) {
    val s by vm.ui.collectAsState()
    val stepNo = s.step.ordinal + 1
    Scaffold(topBar = {
        com.asoc.ping.ui.components.HyleTopBar("Set up Ping · step $stepNo of 4", onBack = null) {
            com.asystemofcells.hyle.cells.HyleButton("Skip setup", onClick = { vm.finish(); onDone() }, secondary = true)
        }
    }) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (s.step) {
                FirstRunStep.PROJECT -> ProjectStep(vm)
                FirstRunStep.GITHUB -> GithubStep(vm, s)
                FirstRunStep.MAIL -> MailStep(vm)
                FirstRunStep.SYNC -> SyncStep(vm, s, onDone)
            }
            s.error?.let { Text("⚠ $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun ProjectStep(vm: FirstRunViewModel) {
    var name by remember { mutableStateOf("") }
    var pkg by remember { mutableStateOf("") }
    Text("Create your first project", style = MaterialTheme.typography.titleLarge)
    InfoText("A project is one of your apps. Its GitHub issues, support mail and Play reviews are grouped together.")
    com.asystemofcells.hyle.cells.HyleField(name, { name = it }, label = "App name", singleLine = true, modifier = Modifier.fillMaxWidth())
    com.asystemofcells.hyle.cells.HyleField(pkg, { pkg = it }, label = "Play package name (optional, e.g. com.example.app)", singleLine = true, modifier = Modifier.fillMaxWidth())
    com.asystemofcells.hyle.cells.HyleButton("Next: connect GitHub", onClick = { vm.createProject(name, pkg) }, enabled = name.isNotBlank())
    Text("How much should Ping explain?", style = MaterialTheme.typography.titleMedium)
    val current = com.asoc.ping.ui.guidance.LocalGuidance.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.asoc.ping.ui.guidance.Guidance.entries.forEach { g ->
            com.asystemofcells.hyle.cells.HyleChip(selected = g == current, onClick = { vm.setGuidance(g) }, label = "${g.glyph} ${g.label}")
        }
    }
    InfoText("You can change this any time in Settings → Guidance.")
}

@Composable
private fun GithubStep(vm: FirstRunViewModel, s: FirstRunUi) {
    var token by remember { mutableStateOf("") }
    Text("Connect GitHub", style = MaterialTheme.typography.titleLarge)
    InfoText(
        "Create a fine-grained personal access token at github.com → Settings → Developer settings. " +
            "Pick the repositories to read. Permissions: Issues = Read and write, Metadata = Read. " +
            "The token is stored encrypted on this phone and sent only to GitHub.",
    )
    if (!s.githubConnected) {
        com.asystemofcells.hyle.cells.HyleField(token, { token = it }, label = "GitHub token", singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.asystemofcells.hyle.cells.HyleButton("Check token", onClick = { vm.connectGithub(token) }, enabled = token.isNotBlank() && !s.busy)
            com.asystemofcells.hyle.cells.HyleButton("Skip for now", onClick = vm::skipGithub, secondary = true)
        }
        if (s.busy) CircularProgressIndicator()
    } else {
        Text("✓ Token accepted. Choose the repo for this project:", style = MaterialTheme.typography.bodyMedium)
        s.repos.forEach { r ->
            com.asystemofcells.hyle.cells.HyleCard(onClick = { vm.chooseRepo(r.fullName) }) {
                Text("${r.fullName}${if (r.isPrivate) "  · private" else "  · public"}")
            }
        }
        com.asystemofcells.hyle.cells.HyleButton("Skip for now", onClick = vm::skipGithub, secondary = true)
    }
}

@Composable
private fun MailStep(vm: FirstRunViewModel) {
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("993") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    Text("Add your support mailbox", style = MaterialTheme.typography.titleLarge)
    InfoText("Ping reads mail over IMAP with an app password (not your normal password). It never sends mail. Gmail sign-in can be added later in Settings; it is optional.")
    com.asystemofcells.hyle.cells.HyleField(host, { host = it }, label = "IMAP server, e.g. imap.example.com", singleLine = true, modifier = Modifier.fillMaxWidth())
    com.asystemofcells.hyle.cells.HyleField(port, { port = it }, label = "Port", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
    com.asystemofcells.hyle.cells.HyleField(user, { user = it }, label = "Username", singleLine = true, modifier = Modifier.fillMaxWidth())
    com.asystemofcells.hyle.cells.HyleField(pass, { pass = it }, label = "App password", singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    com.asystemofcells.hyle.cells.HyleField(filter, { filter = it }, label = "Route to this project when… (optional)", placeholder = "subject contains \"[MyApp]\"", singleLine = true, modifier = Modifier.fillMaxWidth())
    InfoText("Unmatched mail goes to the Inbox project.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.asystemofcells.hyle.cells.HyleButton("Add mailbox", onClick = { vm.addMailbox(host, port.toIntOrNull() ?: 993, user, pass, filter) }, enabled = host.isNotBlank() && user.isNotBlank())
        com.asystemofcells.hyle.cells.HyleButton("Skip for now", onClick = vm::skipMail, secondary = true)
    }
}

@Composable
private fun SyncStep(vm: FirstRunViewModel, s: FirstRunUi, onDone: () -> Unit) {
    Text("First sync", style = MaterialTheme.typography.titleLarge)
    when {
        s.busy -> { CircularProgressIndicator(); Text("Syncing your sources…") }
        s.syncSummary == null -> {
            InfoText("Ping will now fetch issues and mail. After this it syncs in the background.")
            com.asystemofcells.hyle.cells.HyleButton("Sync now", onClick = vm::runFirstSync)
            com.asystemofcells.hyle.cells.HyleButton("Finish without syncing", onClick = { vm.finish(); onDone() }, secondary = true)
        }
        else -> {
            Text(s.syncSummary, style = MaterialTheme.typography.bodyMedium)
            val now = System.currentTimeMillis()
            s.health.map { HealthFormat.row(it, now) }.forEach { r ->
                com.asystemofcells.hyle.cells.HyleCard {
                    Column(Modifier.padding(12.dp)) {
                        Text(r.sourceKey, style = MaterialTheme.typography.titleSmall)
                        Text("${r.glyph} ${r.state} · ${r.lastSuccess}", style = MaterialTheme.typography.bodySmall)
                        r.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            com.asystemofcells.hyle.cells.HyleButton("Open Ping", onClick = { vm.finish(); onDone() })
            com.asystemofcells.hyle.cells.HyleButton("Sync again", onClick = vm::runFirstSync, secondary = true)
        }
    }
}
