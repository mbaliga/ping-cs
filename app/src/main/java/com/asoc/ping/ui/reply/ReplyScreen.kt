package com.asoc.ping.ui.reply

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.domain.ai.Provenance
import com.asoc.ping.ui.components.InfoText
import com.asoc.ping.ui.components.ProvenanceBadge
import java.text.DateFormat
import java.util.Date
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplyScreen(viewModel: ReplyViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val max = PlayReviewRepository.MAX_REPLY_CHARS
    val editing = state.previouslySent != null

    Scaffold(
        topBar = {
            com.asoc.ping.ui.components.HyleTopBar(
                when (state.channel) { com.asoc.ping.domain.model.ReplyChannel.PLAY -> if (editing) "Edit reply" else "Reply to review"; com.asoc.ping.domain.model.ReplyChannel.GITHUB_COMMENT -> "Comment on issue"; com.asoc.ping.domain.model.ReplyChannel.EMAIL_HANDOFF -> "Reply by email"; else -> "Reply" },
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val signal = state.signal
            if (signal == null) { Text("Loading…"); return@Column }
            com.asystemofcells.hyle.cells.HyleCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(com.asoc.ping.domain.model.ReplyChannels.origin(signal), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${state.channel.glyph} ${state.channel.label}", style = MaterialTheme.typography.labelMedium)
                    if (signal.type == com.asoc.ping.domain.model.SignalType.PLAY_REVIEW) Text("★ ${signal.rating ?: "?"}/5 · ${signal.authorName ?: "Anonymous"}", style = MaterialTheme.typography.labelLarge)
                    else Text(signal.title, style = MaterialTheme.typography.labelLarge)
                    Text(signal.body.ifBlank { "(no text)" }, style = MaterialTheme.typography.bodyMedium)
                    // Google's translation, when Play supplied one; the original above is always shown.
                    state.translation?.let {
                        Text("Translation (Google Play)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    state.language?.let { Text("Review language: $it — reply in the same language", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (signal.editedAt != null && signal.repliedAt != null && signal.editedAt > signal.repliedAt) {
                        Text("◐ This review was edited after your reply.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (state.aiConfigured) {
                com.asystemofcells.hyle.cells.HyleButton(if (state.aiBusy) "Drafting…" else "Draft with AI", onClick = viewModel::requestAiDraft, enabled = !state.aiBusy, secondary = true)
            } else InfoText("AI drafting is off. Set a model in Settings to enable it; you can always write the reply yourself.")
            state.aiError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (state.channel != com.asoc.ping.domain.model.ReplyChannel.NONE && state.macros.isNotEmpty()) {
                Text("Macros", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.macros.size) { i -> val m = state.macros[i]; com.asystemofcells.hyle.cells.HyleChip(selected = false, onClick = { viewModel.insertMacro(m) }, label = m.name) }
                }
                if (state.unresolved.isNotEmpty()) Text("◌ Fill in before sending: ${state.unresolved.joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            var showSuggestion by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            val guidance = com.asoc.ping.ui.guidance.LocalGuidance.current
            if (state.aiDraft != null && !guidance.suggestionExpanded && !showSuggestion) {
                com.asystemofcells.hyle.cells.HyleChip(selected = false, onClick = { showSuggestion = true }, label = "◇ Show suggested draft")
            }
            state.aiDraft?.takeIf { guidance.suggestionExpanded || showSuggestion }?.let { d ->
                val text = runCatching { Json.parseToJsonElement(d.payloadJson).jsonObject["text"]?.jsonPrimitive?.content }.getOrNull().orEmpty()
                com.asystemofcells.hyle.cells.HyleCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Suggested draft", style = MaterialTheme.typography.labelLarge)
                        Text(text)
                        ProvenanceBadge(Provenance.parse(d.provenance), d.model)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.asystemofcells.hyle.cells.HyleButton("Use draft", onClick = viewModel::useAiDraft)
                            com.asystemofcells.hyle.cells.HyleButton("Dismiss", onClick = viewModel::dismissAiDraft, secondary = true)
                        }
                        InfoText("Using a draft only fills the box below. Nothing is sent until you confirm.")
                    }
                }
            }

            com.asystemofcells.hyle.cells.HyleField(
                value = state.draftText, onValueChange = viewModel::updateDraft,
                label = "Your reply", singleLine = false, modifier = Modifier.fillMaxWidth(),
            )
            // Play's 350 is a wall the text cannot cross (the view model truncates), so the counter only says where you are.
            if (state.channel == com.asoc.ping.domain.model.ReplyChannel.PLAY) {
                Text("${state.length}/$max" + if (state.length >= max) " · at Google Play's limit" else "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (state.channel) {
                com.asoc.ping.domain.model.ReplyChannel.PLAY, com.asoc.ping.domain.model.ReplyChannel.GITHUB_COMMENT -> {
                    com.asystemofcells.hyle.cells.HyleButton(
                        if (state.checking) "Checking the repo…" else if (editing) "Review changes…" else "Review & send…",
                        onClick = viewModel::requestSend,
                        enabled = state.draftText.isNotBlank() && !state.overLimit && state.sendState != SendState.Sending && !state.checking && state.unresolved.isEmpty(),
                    )
                    InfoText("You'll see the exact text and where it goes, and confirm, before anything is sent. A failed send is never retried on its own.")
                }
                com.asoc.ping.domain.model.ReplyChannel.EMAIL_HANDOFF -> {
                    com.asystemofcells.hyle.cells.HyleButton("Open in mail app", onClick = {
                        viewModel.handoffToMail()?.let { d ->
                            val i = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse(d.mailtoUri))
                            runCatching { context.startActivity(android.content.Intent.createChooser(i, "Reply in mail app")) }
                        }
                    }, enabled = state.draftText.isNotBlank())
                    InfoText("Ping never sends email. This opens your mail app with the recipient, subject, thread reference and this text filled in; you send it there.")
                }
                com.asoc.ping.domain.model.ReplyChannel.NONE -> InfoText("This signal has no reply channel.")
            }

            when (val s = state.sendState) {
                SendState.Sending -> Text("Sending…")
                SendState.Sent -> Column { Text("✓ Sent.", style = MaterialTheme.typography.titleMedium); state.sentUrl?.let { Text(it, style = MaterialTheme.typography.bodySmall) } }
                is SendState.Failed -> Text("✕ Not sent: ${s.message} Needs your attention. Review and confirm again to retry.", color = MaterialTheme.colorScheme.error)
                SendState.Idle -> Unit
            }

            if (state.log.isNotEmpty()) {
                Text("Reply log", style = MaterialTheme.typography.titleMedium)
                state.log.forEach { e ->
                    Text(
                        "${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(e.sentAt))} · ${e.outcome}" + (e.httpStatus?.let { " · HTTP $it" } ?: "") + (e.destination?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(e.textSent, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    state.pending?.let { o ->
        com.asoc.ping.ui.components.ReviewSheet(
            title = if (editing && o is PlayReply) "Replace your public reply?" else "Review & send",
            destination = o.destination,
            exactText = o.exactText,
            counter = if (o is PlayReply) "${o.exactText.length}/$max characters" else "${o.exactText.length} characters",
            visibility = visibilityLine(o),
            firstTime = state.firstPublicSend,
            confirmLabel = if (o is PlayReply) "Hold to send to Google Play" else "Hold to post to GitHub",
            effect = if (o is PlayReply) "Send reply to Google Play" else "Post comment to GitHub",
            onConfirm = viewModel::confirmAndSend,
            onCancel = viewModel::cancelSend,
        ) {
            val prev = state.previouslySent
            if (o is PlayReply && prev != null && prev != o.exactText) {
                val d = ReplyDiff.of(prev, o.exactText)
                Text("Changes", style = MaterialTheme.typography.labelLarge)
                Text(buildAnnotatedString {
                    append(d.prefix)
                    if (d.removed.isNotEmpty()) withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append("[− ${d.removed}]") }
                    if (d.added.isNotEmpty()) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("[+ ${d.added}]") }
                    append(d.suffix)
                })
            }
        }
    }
}

/** The public/private line shown in every confirm dialog. */
fun visibilityLine(o: Outbound): String = when (o) {
    is PlayReply -> "⚠ This will be public: it is posted under your developer name on Google Play."
    else -> when (o.isPublic) {
        false -> "This repo is private; only people with access will see it."
        true -> "⚠ This will be public: anyone can read it on GitHub."
        null -> "⚠ Could not check whether this repo is public. Treat this as public."
    }
}
