package com.asoc.ping.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.asystemofcells.hyle.cells.HyleButton
import com.asystemofcells.hyle.cells.HyleCard
import com.asystemofcells.hyle.cells.HyleChip
import com.asystemofcells.hyle.cells.HyleField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.asoc.ping.BuildConfig
import com.asoc.ping.data.mail.MailboxKind
import com.asoc.ping.domain.ai.Provenance
import com.asoc.ping.domain.ai.ProviderPreset
import com.asoc.ping.ui.components.InfoText
import com.asoc.ping.ui.components.ProvenanceBadge
import com.asoc.ping.work.PollScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoom(vm: SettingsActions, headerDrag: Modifier, onOpenModels: () -> Unit = {}, clock: () -> Long = { System.currentTimeMillis() }) {
    val s by vm.uiState.collectAsState()
    val boxes by vm.mailboxes.collectAsState()
    val health by vm.sourceHealth.collectAsState()
    val ctx = LocalContext.current
    var token by remember { mutableStateOf("") }
    var playKey by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        com.asoc.ping.ui.rooms.RoomHeader("Settings", com.asoc.ping.ui.rooms.Room.SETTINGS.glyph, headerDrag)
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            s.status?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) } }

            item {
                Section("Source health", "Each source Ping reads, with its last sync result in plain words.") {
                    if (health.isEmpty()) InfoText("No sync has run yet. Add a source, then pull down on Home to sync.")
                    val now = clock()
                    health.map { com.asoc.ping.data.sync.HealthFormat.row(it, now) }.forEach { r ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(r.sourceKey, style = MaterialTheme.typography.titleSmall)
                                Text("${r.glyph} ${r.state}", style = MaterialTheme.typography.bodyMedium)
                                Text(r.lastSuccess, style = MaterialTheme.typography.bodySmall)
                                r.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }

            item {
                Section("Accounts", "One GitHub token and one Play service account serve every project. Secrets are encrypted with the Android Keystore and sent only to their own service.") {
                    HyleField(token, { token = it }, label = if (s.hasGithubToken) "GitHub token (saved — enter to replace)" else "GitHub personal access token", singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    HyleButton("Save token", onClick = { vm.saveGithubToken(token); token = "" }, enabled = token.isNotBlank())
                    HyleField(playKey, { playKey = it }, label = if (s.hasPlayKey) "Play service-account JSON (saved — paste to replace)" else "Play service-account JSON", singleLine = false, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    HyleButton("Save key", onClick = { vm.savePlayKey(playKey); playKey = "" }, enabled = playKey.isNotBlank())
                    HyleButton("Clear all credentials", onClick = vm::clearCredentials, secondary = true)
                }
            }

            item {
                Section("Support mailboxes", "Mail is read-only. Use an IMAP app-password, or Gmail sign-in (read-only scope). Route mail to projects with a mail filter on each project.") {
                    boxes.forEach { m ->
                        HyleCard {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text("✉ ${m.label}", style = MaterialTheme.typography.titleMedium)
                                        Text("${m.kind} · ${m.username} · ${m.folder}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(if (vm.hasMailSecret(m)) "Credential saved" else "No credential yet", style = MaterialTheme.typography.bodySmall)
                                    }
                                    HyleChip(selected = m.enabled, onClick = { vm.setMailboxEnabled(m, !m.enabled) }, label = if (m.enabled) "✓ On" else "○ Off")
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (m.kind == MailboxKind.GMAIL.name) {
                                        HyleButton("Sign in with Google", onClick = {
                                            val url = vm.beginGmailAuth(m)
                                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                        }, secondary = true)
                                    }
                                    HyleButton("Remove", onClick = { vm.deleteMailbox(m) }, secondary = true)
                                }
                            }
                        }
                    }
                    AddMailbox(vm)
                }
            }

            item {
                Section("Models", "Where AI suggestions come from: a model on this phone (through ASOM) or a cloud provider with your own key.") {
                    val preset = s.aiPreset
                    Text(when {
                        preset == null -> "○ AI is off"
                        preset.local -> "◉ On this phone · ${preset.label}"
                        else -> "◌ Cloud · ${preset.label}"
                    }, style = MaterialTheme.typography.bodyLarge)
                    HyleButton("Open Models", onClick = onOpenModels)
                }
            }

            item {
                Section("Sync", "How often Ping checks for new reviews, issues and mail while you're online. You can always pull down on Home to sync now.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PollScheduler.INTERVAL_CHOICES_MINUTES.forEach { m ->
                            HyleChip(selected = s.intervalMinutes == m, onClick = { vm.setInterval(m) }, label = "$m min")
                        }
                    }
                    val permission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
                        vm.setNotifyNew(granted)
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        com.asystemofcells.hyle.cells.HyleSwitch(checked = s.notifyNew, onCheckedChange = { on ->
                            if (on) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS) else vm.setNotifyNew(false)
                        })
                        Text(if (s.notifyNew) "✓ Notify me of new signals" else "○ Notify me of new signals", style = MaterialTheme.typography.bodyLarge)
                    }
                    InfoText("After a background sync, one notification per app with new unanswered reviews, issues or mail. The lock screen shows counts only. Off by default.")
                    if (s.notifyNew) {
                        var n by remember(s.spikeThreshold) { mutableStateOf(s.spikeThreshold.toString()) }
                        var w by remember(s.spikeWindowHours) { mutableStateOf(s.spikeWindowHours.toString()) }
                        Text("Low-rating alert", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HyleField(n, { n = it.filter(Char::isDigit).take(3) }, label = "Reviews rated 1–2★", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            HyleField(w, { w = it.filter(Char::isDigit).take(3) }, label = "within hours", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        }
                        HyleButton("Save alert", onClick = { vm.setSpike(n.toIntOrNull() ?: 0, w.toIntOrNull() ?: 0) }, secondary = true)
                        InfoText("Alerts once when that many low ratings for one app arrive within the window. 0 turns it off.")
                    }
                }
            }

            item { MacrosSection(vm) }

            item {
                Section("Feel", null) {
                    val hapticsOn by vm.haptics.collectAsState()
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        com.asystemofcells.hyle.cells.HyleSwitch(checked = hapticsOn, onCheckedChange = vm::setHaptics)
                        Text(if (hapticsOn) "✓ Haptics" else "○ Haptics", style = MaterialTheme.typography.bodyLarge)
                    }
                    InfoText("A tick on taps and a confirm pulse when a held Send completes. Ping has no sounds.")
                }
            }

            item {
                Section("Guidance", "How much Ping explains as you work.") {
                    val current = com.asoc.ping.ui.guidance.LocalGuidance.current
                    com.asoc.ping.ui.guidance.Guidance.entries.forEach { g ->
                        com.asystemofcells.hyle.cells.HyleCard(onClick = { vm.setGuidance(g) }, selected = g == current) {
                            Text("${g.glyph} ${g.label}", style = MaterialTheme.typography.titleMedium)
                            Text(g.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                Section("About", null) {
                    Text("Ping ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "No telemetry, no analytics, no automatic sends. Network calls go only to the services you configure: Google Play Developer API, GitHub API, your mail server or Gmail, and the AI model provider you choose.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (BuildConfig.DEBUG) {
                        HyleButton("Export diagnostics (debug)", onClick = { vm.shareDiagnostics(ctx) }, secondary = true)
                        InfoText("Versions, device and row counts only — no message text, no credentials.")
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, info: String?, content: @Composable () -> Unit) {
    HyleCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            info?.let { InfoText(it) }
            content()
        }
    }
}

@Composable
private fun AddMailbox(vm: SettingsActions) {
    var open by remember { mutableStateOf(false) }
    if (!open) { HyleButton("Add mailbox", onClick = { open = true }, secondary = true); return }
    var kind by remember { mutableStateOf(MailboxKind.IMAP) }
    var label by remember { mutableStateOf("Support") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("993") }
    var user by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("INBOX") }
    var secret by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HyleChip(selected = kind == MailboxKind.IMAP, onClick = { kind = MailboxKind.IMAP }, label = "IMAP")
            HyleChip(selected = kind == MailboxKind.GMAIL, onClick = { kind = MailboxKind.GMAIL }, label = "Gmail")
        }
        HyleField(label, { label = it }, label = "Name", singleLine = true, modifier = Modifier.fillMaxWidth())
        HyleField(host, { host = it }, label = if (kind == MailboxKind.IMAP) "IMAP server, e.g. imap.example.com" else "Google OAuth client ID", singleLine = true, modifier = Modifier.fillMaxWidth())
        if (kind == MailboxKind.IMAP) HyleField(port, { port = it }, label = "Port", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        HyleField(user, { user = it }, label = if (kind == MailboxKind.IMAP) "Username" else "Gmail address", singleLine = true, modifier = Modifier.fillMaxWidth())
        HyleField(folder, { folder = it }, label = if (kind == MailboxKind.IMAP) "Folder" else "Gmail label (inbox, …)", singleLine = true, modifier = Modifier.fillMaxWidth())
        if (kind == MailboxKind.IMAP) HyleField(secret, { secret = it }, label = "App password", singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HyleButton("Add", onClick = { vm.addMailbox(label, kind, host, port.toIntOrNull() ?: 993, user, folder, secret); open = false })
            HyleButton("Cancel", onClick = { open = false }, secondary = true)
        }
    }
}

@Composable
internal fun AiSection(s: SettingsUiState, vm: SettingsActions) {
    var preset by remember(s.aiPreset) { mutableStateOf(s.aiPreset) }
    var url by remember(s.aiPreset, s.aiBaseUrl) { mutableStateOf(s.aiBaseUrl.ifBlank { s.aiPreset?.baseUrl.orEmpty() }) }
    var model by remember(s.aiPreset, s.aiModel) { mutableStateOf(s.aiModel.ifBlank { s.aiPreset?.defaultModel.orEmpty() }) }
    var key by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    Section("AI suggestions", "AI only suggests. Severity, titles, merges and reply drafts are applied only when you tap Accept. Auto-reply does not exist.") {
        Box(preset, menu, { menu = it }) { p ->
            preset = p; url = p?.baseUrl.orEmpty(); model = p?.defaultModel.orEmpty()
        }
        preset?.let { p ->
            ProvenanceBadge(if (p.local) Provenance.Local else Provenance.Cloud(p.name.lowercase()), model.ifBlank { p.defaultModel })
            HyleField(url, { url = it }, label = "Base URL", singleLine = true, modifier = Modifier.fillMaxWidth())
            HyleField(model, { model = it }, label = "Model", singleLine = true, modifier = Modifier.fillMaxWidth())
            if (!p.local) HyleField(key, { key = it }, label = if (s.hasAiKey) "API key (saved — enter to replace)" else "API key", singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            InfoText(if (p.local) "Runs on your device / local network. Nothing leaves it." else "Review text is sent to ${java.net.URI(url).host ?: url} when you run an AI action. The key is sent only there.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HyleButton(if (preset == null) "Turn AI off" else "Save", onClick = { vm.saveAi(preset, url, model, key); key = "" })
            if (preset != null) HyleButton("Test", onClick = vm::testAi, enabled = !s.busy, secondary = true)
            if (s.hasAiKey) HyleButton("Clear key", onClick = vm::clearAiKey, secondary = true)
        }
    }
}

@Composable
private fun Box(current: ProviderPreset?, expanded: Boolean, setExpanded: (Boolean) -> Unit, onPick: (ProviderPreset?) -> Unit) {
    Column {
        HyleButton(current?.label ?: "Off — choose a provider", onClick = { setExpanded(true) }, secondary = true)
        DropdownMenu(expanded = expanded, onDismissRequest = { setExpanded(false) }) {
            DropdownMenuItem(text = { Text("Off") }, onClick = { onPick(null); setExpanded(false) })
            ProviderPreset.entries.forEach { p ->
                DropdownMenuItem(text = { Text((if (p.local) "◉ " else "◌ ") + p.label) }, onClick = { onPick(p); setExpanded(false) })
            }
        }
    }
}

/** Settings → Macros: named replies with {name} {app} {version} {changelog}, and the tone line for AI drafts. */
@Composable
private fun MacrosSection(vm: SettingsActions) {
    val macros by vm.macros.collectAsState()
    val tone by vm.tone.collectAsState()
    var toneDraft by remember(tone) { mutableStateOf(tone) }
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    Section("Macros", "Named replies. Variables: {name} {app} {version} {changelog}. A macro only fills the composer; you still review and hold to send.") {
        macros.forEach { m ->
            HyleCard(onClick = { name = m.name; body = m.body }) {
                Text(m.name, style = MaterialTheme.typography.titleMedium)
                Text(m.body, style = MaterialTheme.typography.bodySmall)
            }
        }
        HyleField(name, { name = it }, label = "Macro name", modifier = Modifier.fillMaxWidth())
        HyleField(body, { body = it }, label = "Text", singleLine = false, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HyleButton("Save macro", onClick = { vm.saveMacro(name, body); name = ""; body = "" }, enabled = name.isNotBlank() && body.isNotBlank())
            if (macros.any { it.name == name.trim() }) HyleButton("Delete", onClick = { vm.deleteMacro(name); name = ""; body = "" }, secondary = true)
        }
        Text("Tone line", style = MaterialTheme.typography.titleMedium)
        HyleField(toneDraft, { toneDraft = it }, label = "e.g. warm, brief, no exclamation marks", modifier = Modifier.fillMaxWidth())
        HyleButton("Save tone", onClick = { vm.setTone(toneDraft) }, secondary = true, enabled = toneDraft != tone)
        InfoText("AI reply drafts are asked to follow the tone line. They are still only suggestions.")
    }
}
