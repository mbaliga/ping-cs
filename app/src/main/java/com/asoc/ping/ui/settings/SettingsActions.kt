package com.asoc.ping.ui.settings

import android.content.Context
import com.asoc.ping.data.db.entities.MailboxEntity
import com.asoc.ping.data.db.entities.SourceHealthEntity
import com.asoc.ping.data.macros.Macro
import com.asoc.ping.data.mail.MailboxKind
import com.asoc.ping.domain.ai.ProviderPreset
import com.asoc.ping.ui.guidance.Guidance
import kotlinx.coroutines.flow.StateFlow

/** What the Settings room reads and asks for. [SettingsViewModel] implements it; screenshot tests pass a fake. */
interface SettingsActions {
    val uiState: StateFlow<SettingsUiState>
    val mailboxes: StateFlow<List<MailboxEntity>>
    val sourceHealth: StateFlow<List<SourceHealthEntity>>
    val haptics: StateFlow<Boolean>
    val macros: StateFlow<List<Macro>>
    val tone: StateFlow<String>
    fun saveGithubToken(t: String)
    fun savePlayKey(json: String)
    fun clearCredentials()
    fun setNotifyNew(on: Boolean)
    fun setSpike(threshold: Int, windowHours: Int)
    fun setGuidance(g: Guidance)
    fun setHaptics(on: Boolean)
    fun saveMacro(name: String, body: String)
    fun deleteMacro(name: String)
    fun setTone(line: String)
    fun setInterval(minutes: Int)
    fun addMailbox(label: String, kind: MailboxKind, host: String, port: Int, user: String, folder: String, secret: String)
    fun setMailboxEnabled(m: MailboxEntity, on: Boolean)
    fun deleteMailbox(m: MailboxEntity)
    fun hasMailSecret(m: MailboxEntity): Boolean
    fun beginGmailAuth(m: MailboxEntity): String
    fun shareDiagnostics(context: Context)
    fun saveAi(preset: ProviderPreset?, baseUrl: String, model: String, key: String)
    fun clearAiKey()
    fun testAi()
}
