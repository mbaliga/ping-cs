package com.asoc.ping.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.data.db.entities.MailboxEntity
import com.asoc.ping.data.mail.GmailOAuth
import com.asoc.ping.data.mail.MailPollRepository
import com.asoc.ping.data.mail.MailboxKind
import com.asoc.ping.di.AppContainer
import com.asoc.ping.domain.ai.AiException
import com.asoc.ping.domain.ai.ProviderPreset
import com.asoc.ping.work.PollScheduler
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val hasGithubToken: Boolean = false,
    val hasPlayKey: Boolean = false,
    val aiPreset: ProviderPreset? = null,
    val aiBaseUrl: String = "",
    val aiModel: String = "",
    val hasAiKey: Boolean = false,
    val intervalMinutes: Int = 30,
    val notifyNew: Boolean = false,
    val spikeThreshold: Int = 5,
    val spikeWindowHours: Int = 24,
    val busy: Boolean = false,
    val status: String? = null,
)

class SettingsViewModel(private val c: AppContainer) : ViewModel(), SettingsActions {
    private val _ui = MutableStateFlow(load())
    override val uiState: StateFlow<SettingsUiState> = _ui.asStateFlow()

    override val mailboxes: StateFlow<List<MailboxEntity>> = c.database.projectDao().observeMailboxes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    override val sourceHealth: StateFlow<List<com.asoc.ping.data.db.entities.SourceHealthEntity>> = c.database.sourceHealthDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun load() = SettingsUiState(
        hasGithubToken = c.credentialStore.hasGithubToken(),
        hasPlayKey = c.credentialStore.hasPlayServiceAccountKey(),
        aiPreset = c.settingsStore.aiPreset?.let { runCatching { ProviderPreset.valueOf(it) }.getOrNull() },
        aiBaseUrl = c.settingsStore.aiBaseUrl.orEmpty(),
        aiModel = c.settingsStore.aiModel.orEmpty(),
        hasAiKey = !c.credentialStore.getSecret(AppContainer.AI_KEY).isNullOrBlank(),
        intervalMinutes = c.settingsStore.pollIntervalMinutes,
        notifyNew = c.settingsStore.notifyNewSignals,
        spikeThreshold = c.settingsStore.spikeThreshold,
        spikeWindowHours = c.settingsStore.spikeWindowHours,
    )

    private fun say(msg: String) = _ui.update { it.copy(status = msg) }

    override fun saveGithubToken(t: String) { c.credentialStore.putGithubToken(t.trim()); _ui.value = load().copy(status = "GitHub token saved (encrypted)") }
    override fun savePlayKey(json: String) {
        try {
            c.playServiceAccountAuthForValidation().parseKey(json)
            c.credentialStore.putPlayServiceAccountKeyJson(json); _ui.value = load().copy(status = "Play key saved (encrypted)")
        } catch (e: Exception) { say("That doesn't look like a service-account key JSON") }
    }
    override fun clearCredentials() { c.credentialStore.clearAll(); _ui.value = load().copy(status = "All credentials cleared") }

    override fun setNotifyNew(on: Boolean) {
        c.settingsStore.notifyNewSignals = on
        // Start from now: turning it on never floods you with everything already in the app.
        if (on) c.settingsStore.notifiedUpTo = System.currentTimeMillis()
        _ui.value = load().copy(status = if (on) "New-signal notifications on" else "New-signal notifications off")
    }

    override fun setGuidance(g: com.asoc.ping.ui.guidance.Guidance) { c.setGuidance(g) }

    override val haptics = c.haptics
    override fun setHaptics(on: Boolean) { c.setHaptics(on) }

    override val macros = c.macroStore.macros
    override val tone = c.macroStore.tone
    override fun saveMacro(name: String, body: String) { c.macroStore.saveMacro(com.asoc.ping.data.macros.Macro(name.trim(), body.trim())); say("Macro saved") }
    override fun deleteMacro(name: String) { c.macroStore.deleteMacro(name.trim()); say("Macro deleted") }
    override fun setTone(line: String) { c.macroStore.setTone(line); say("Tone line saved") }

    override fun setSpike(threshold: Int, windowHours: Int) {
        c.settingsStore.spikeThreshold = threshold.coerceIn(0, 999)
        c.settingsStore.spikeWindowHours = windowHours.coerceIn(0, 999)
        _ui.value = load().copy(status = if (threshold <= 0 || windowHours <= 0) "Low-rating alert off" else "Alert at $threshold low ratings within $windowHours h")
    }

    override fun setInterval(minutes: Int) {
        c.settingsStore.pollIntervalMinutes = minutes
        PollScheduler.schedule(c.appContext, minutes, replace = true)
        // The Sync status widget's "stale" threshold and footer follow the interval.
        com.asoc.ping.widget.CsWidgets.requestRefresh()
        _ui.value = load().copy(status = "Sync every $minutes min (Android may batch it)")
    }

    // ---- mailboxes
    override fun addMailbox(label: String, kind: MailboxKind, host: String, port: Int, user: String, folder: String, secret: String) {
        viewModelScope.launch {
            val id = com.asoc.ping.data.mail.MailboxSetup.add(c.database.projectDao(), c.credentialStore, label, kind, host, port, user, folder, secret)
            say(if (id == null) "Fill in name, server and username" else "Mailbox added")
        }
    }

    override fun setMailboxEnabled(m: MailboxEntity, on: Boolean) { viewModelScope.launch { c.database.projectDao().upsertMailbox(m.copy(enabled = on)) } }
    override fun deleteMailbox(m: MailboxEntity) {
        viewModelScope.launch {
            c.database.projectDao().deleteMailbox(m.id); c.credentialStore.clearSecret(MailPollRepository.secretName(m.id))
        }
    }
    override fun hasMailSecret(m: MailboxEntity): Boolean = c.credentialStore.getSecret(MailPollRepository.secretName(m.id)) != null

    /** Returns the consent URL to open in the browser. */
    override fun beginGmailAuth(m: MailboxEntity): String {
        val verifier = GmailOAuth.newVerifier()
        val state = UUID.randomUUID().toString()
        c.settingsStore.pendingGmailAuth = "${m.id}|$verifier|$state"
        return GmailOAuth.authUrl(m.host, verifier, state)
    }

    override fun shareDiagnostics(context: android.content.Context) {
        viewModelScope.launch { try { Diagnostics.share(context, c) } catch (e: Exception) { say("Diagnostics failed: ${e.message}") } }
    }

    // ---- AI
    override fun saveAi(preset: ProviderPreset?, baseUrl: String, model: String, key: String) {
        c.settingsStore.aiPreset = preset?.name
        c.settingsStore.aiBaseUrl = baseUrl.trim().takeIf { it.isNotEmpty() && it != preset?.baseUrl }
        c.settingsStore.aiModel = model.trim().takeIf { it.isNotEmpty() && it != preset?.defaultModel }
        if (key.isNotBlank()) c.credentialStore.putSecret(AppContainer.AI_KEY, key.trim())
        _ui.value = load().copy(status = if (preset == null) "AI turned off" else "AI provider saved")
    }

    override fun clearAiKey() { c.credentialStore.clearSecret(AppContainer.AI_KEY); _ui.value = load().copy(status = "AI key cleared") }

    override fun testAi() {
        val p = c.currentProvider()
        if (p == null) { say("Choose a provider (and key, for cloud providers) first"); return }
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, status = "Contacting ${p.displayName}…") }
            val msg = try {
                p.complete("Reply with the single word: ok", "ping", maxTokens = 8)
                "${p.displayName} responded"
            } catch (e: AiException) { e.message ?: "Failed" }
            _ui.update { it.copy(busy = false, status = msg) }
        }
    }
}
