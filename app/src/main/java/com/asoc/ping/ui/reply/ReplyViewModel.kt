package com.asoc.ping.ui.reply

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.data.db.entities.ReplyLogEntity
import com.asoc.ping.data.db.entities.SuggestionEntity
import com.asoc.ping.data.play.PlayReviewRepository
import com.asoc.ping.di.AppContainer
import com.asoc.ping.data.github.GithubIssueRef
import com.asoc.ping.domain.model.MailHandoff
import com.asoc.ping.domain.model.ReplyChannel
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.Signal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface SendState {
    data object Idle : SendState
    data object Sending : SendState
    data object Sent : SendState
    data class Failed(val message: String) : SendState
}

data class ReplyUiState(
    val signal: Signal? = null,
    val draftText: String = "",
    val sendState: SendState = SendState.Idle,
    val log: List<ReplyLogEntity> = emptyList(),
    val aiConfigured: Boolean = false,
    val aiDraft: SuggestionEntity? = null,
    val aiBusy: Boolean = false,
    val aiError: String? = null,
    val pending: Outbound? = null,
    val sentUrl: String? = null,
    val checking: Boolean = false,
    /** True until the first public send is confirmed: the review sheet then shows the note in full. */
    val firstPublicSend: Boolean = false,
    val macros: List<com.asoc.ping.data.macros.Macro> = emptyList(),
    /** Variables a macro could not fill; shown so nothing is sent with a placeholder in it. */
    val unresolved: List<String> = emptyList(),
) {
    val channel: ReplyChannel get() = signal?.let(ReplyChannels::of) ?: ReplyChannel.NONE
    val length get() = draftText.length
    val overLimit get() = channel == ReplyChannel.PLAY && length > PlayReviewRepository.MAX_REPLY_CHARS
    /** Language the review was written in (Play's `reviewerLanguage`), shown so the reply matches it. */
    val language: String? get() = signal?.metadataJson?.let {
        runCatching { Json.parseToJsonElement(it).jsonObject["lang"]?.jsonPrimitive?.content }.getOrNull()?.takeIf { l -> l.isNotBlank() }
    }
    val previouslySent: String? get() = signal?.sentReplyText
    /** Google Play's translation of the review, when it supplied one. */
    val translation: String? get() = signal?.metadataJson?.let {
        runCatching { Json.parseToJsonElement(it).jsonObject["translation"]?.jsonPrimitive?.content }.getOrNull()?.takeIf { t -> t.isNotBlank() }
    }
}

/**
 * Reply is a two-step, human-confirmed flow by design: editing only saves local text;
 * [requestSend] only stores the exact text for the confirm dialog; nothing leaves the phone until
 * [confirmAndSend] is called from that dialog's button. Email is never sent from here: see
 * [handoffToMail]. [confirmAndSend] is the only caller of the Play-reply and GitHub-comment sends
 * (via `ReplySender`, enforced by `OutboundSitesTest`).
 */
class ReplyViewModel(private val sourceKey: String, private val c: AppContainer) : ViewModel() {
    private val sender = ReplySender(c.playReviewRepository, c.gitHubReplyRepository)
    private val _ui = MutableStateFlow(ReplyUiState(aiConfigured = c.suggestionService.isConfigured, firstPublicSend = !c.settingsStore.seenPublicNote))
    val uiState: StateFlow<ReplyUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            c.signalRepository.observeAll().collect { all ->
                val signal = all.find { it.sourceKey == sourceKey } ?: return@collect
                _ui.update { s -> s.copy(signal = signal, draftText = s.draftText.ifBlank { signal.replyDraft ?: signal.sentReplyText.orEmpty() }) }
            }
        }
        viewModelScope.launch { c.database.governanceDao().observeReplyLog(sourceKey).collect { l -> _ui.update { it.copy(log = l) } } }
        viewModelScope.launch { sender.pending.collect { p -> _ui.update { it.copy(pending = p) } } }
        viewModelScope.launch { c.macroStore.macros.collect { m -> _ui.update { it.copy(macros = m) } } }
    }

    fun updateDraft(input: String) {
        // Play's limit is a wall: the text cannot grow past it (04-ROOMS-UX §4).
        val text = if (_ui.value.channel == ReplyChannel.PLAY) input.take(PlayReviewRepository.MAX_REPLY_CHARS) else input
        _ui.update { it.copy(draftText = text, sendState = SendState.Idle, unresolved = it.unresolved.filter { v -> text.contains(v) }) }
        viewModelScope.launch { c.signalRepository.updateReplyDraft(sourceKey, text) }
    }

    /** Fills the composer from a macro (still a draft; nothing is sent). Unfilled variables are flagged. */
    fun insertMacro(m: com.asoc.ping.data.macros.Macro) {
        val sig = _ui.value.signal ?: return
        viewModelScope.launch {
            val app = c.projectRepository.find(sig.projectId)?.name
            val r = com.asoc.ping.data.macros.Macros.resolve(m.body, com.asoc.ping.data.macros.Macros.varsFor(sig, app, c.macroStore.latestRelease(sig.projectId)))
            updateDraft(r.text)
            _ui.update { it.copy(unresolved = r.unresolved) }
        }
    }

    fun requestAiDraft() {
        val sig = _ui.value.signal ?: return
        viewModelScope.launch {
            _ui.update { it.copy(aiBusy = true, aiError = null) }
            try {
                val s = c.suggestionService.suggestReply(sig)
                _ui.update { it.copy(aiDraft = s) }
            } catch (e: Exception) { _ui.update { it.copy(aiError = e.message ?: "AI draft failed") } }
            _ui.update { it.copy(aiBusy = false) }
        }
    }

    fun useAiDraft() {
        val s = _ui.value.aiDraft ?: return
        val text = Json.parseToJsonElement(s.payloadJson).jsonObject["text"]?.jsonPrimitive?.content.orEmpty()
        viewModelScope.launch {
            c.suggestionService.accept(s.id) // user tapped "Use draft": writes replyDraft, does not send
            _ui.update { it.copy(draftText = text, aiDraft = null) }
        }
    }

    fun dismissAiDraft() {
        val s = _ui.value.aiDraft ?: return
        viewModelScope.launch { c.suggestionService.reject(s.id); _ui.update { it.copy(aiDraft = null) } }
    }

    /** Step 1: stores the exact text for the confirm dialog. Sends nothing. */
    fun requestSend() {
        val sig = _ui.value.signal ?: return
        val text = _ui.value.draftText
        when (_ui.value.channel) {
            ReplyChannel.PLAY -> sender.request(PlayReply(sourceKey, text))
            ReplyChannel.GITHUB_COMMENT -> {
                val ref = GithubIssueRef.parse(sig.sourceKey) ?: return
                viewModelScope.launch {
                    _ui.update { it.copy(checking = true, sendState = SendState.Idle) }
                    val pub = withContext(Dispatchers.IO) { c.gitHubWriteClient.isPublic(ref.owner, ref.repo) }
                    sender.request(GithubComment(ref, sig.sourceKey, text, pub))
                    _ui.update { it.copy(checking = false) }
                }
            }
            ReplyChannel.EMAIL_HANDOFF, ReplyChannel.NONE -> Unit
        }
    }

    fun cancelSend() = sender.cancel()

    /** Step 2: called only from the confirm dialog's button. Sends exactly the text the dialog showed. */
    fun confirmAndSend() {
        c.settingsStore.seenPublicNote = true
        _ui.update { it.copy(firstPublicSend = false) }
        viewModelScope.launch {
            _ui.update { it.copy(sendState = SendState.Sending) }
            when (val r = sender.confirmAndSend()) {
                is SendOutcome.Sent -> _ui.update { it.copy(sendState = SendState.Sent, sentUrl = r.url) }
                is SendOutcome.Failed -> _ui.update { it.copy(sendState = SendState.Failed(r.message)) }
                null -> _ui.update { it.copy(sendState = SendState.Idle) }
            }
        }
    }

    /** Email: Ping sends nothing. Records the hand-off and returns what the mail app is opened with. */
    fun handoffToMail(): MailHandoff.Draft? {
        val sig = _ui.value.signal ?: return null
        if (_ui.value.channel != ReplyChannel.EMAIL_HANDOFF) return null
        val draft = MailHandoff.build(sig, _ui.value.draftText)
        viewModelScope.launch {
            c.database.governanceDao().insertReplyLog(
                ReplyLogEntity(signalSourceKey = sourceKey, textSent = draft.body, sentAt = System.currentTimeMillis(), outcome = "HANDED_OFF", httpStatus = null, destination = "mailto:${draft.to}"),
            )
        }
        return draft
    }
}
