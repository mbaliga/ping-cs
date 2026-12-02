package com.asoc.ping.ui.incident

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asoc.ping.data.macros.Macro
import com.asoc.ping.data.macros.ReleaseClose
import com.asoc.ping.data.macros.Resolved
import com.asoc.ping.di.AppContainer
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.ReplyChannels
import com.asoc.ping.domain.model.Signal
import com.asoc.ping.ui.components.HyleTopBar
import com.asoc.ping.ui.components.InfoText
import com.asystemofcells.hyle.cells.HyleButton
import com.asystemofcells.hyle.cells.HyleCard
import com.asystemofcells.hyle.cells.HyleChip
import com.asystemofcells.hyle.cells.HyleField
import com.asystemofcells.hyle.theme.LocalHyleColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ClusterReplyUi(
    val incident: Incident? = null,
    val appName: String? = null,
    val template: String = "",
    val previews: List<Pair<Signal, Resolved>> = emptyList(),
    val macros: List<Macro> = emptyList(),
    val message: String? = null,
)

/**
 * Reply to a cluster (J3) without a new send path: one template becomes a draft for every unanswered
 * signal, each with its own variables filled. Saving writes DRAFTS only; each one is then reviewed and
 * held to send on its own (Replies → Drafts, or the reply screen), through the same confirmed send.
 */
class ClusterReplyViewModel(private val incidentId: String, private val c: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(ClusterReplyUi())
    val ui: StateFlow<ClusterReplyUi> = _ui.asStateFlow()
    private var signals: List<Signal> = emptyList()

    init {
        viewModelScope.launch {
            val inc = c.incidentRepository.getById(incidentId)
            signals = if (inc != null) c.signalRepository.getByIncidentId(incidentId) else emptyList()
            val app = inc?.let { c.projectRepository.find(it.projectId)?.name }
            val macros = c.macroStore.macros.value
            _ui.update { it.copy(incident = inc, appName = app, macros = macros) }
            setTemplate(macros.firstOrNull()?.body.orEmpty())
        }
    }

    fun setTemplate(t: String) {
        val inc = _ui.value.incident ?: return
        val release = c.macroStore.latestRelease(inc.projectId)
        val plan = ReleaseClose.plan(listOf(inc), signals, release, t, _ui.value.appName)
        _ui.update { it.copy(template = t, previews = plan.drafts, message = null) }
    }

    /** Writes drafts for the lines whose variables are all filled. Sends nothing. */
    fun saveDrafts() {
        val ready = _ui.value.previews.filter { it.second.unresolved.isEmpty() && it.second.text.isNotBlank() }
        viewModelScope.launch {
            ready.forEach { (s, r) -> c.signalRepository.updateReplyDraft(s.sourceKey, r.text) }
            val skipped = _ui.value.previews.size - ready.size
            _ui.update { it.copy(message = "${ready.size} draft(s) saved. Review and hold to send each one from Replies → Drafts." + if (skipped > 0) " $skipped skipped: a variable is not filled." else "") }
        }
    }
}

@Composable
fun ClusterReplyScreen(vm: ClusterReplyViewModel, onBack: () -> Unit, onOpenReply: (String) -> Unit) {
    val s by vm.ui.collectAsState()
    val c = LocalHyleColors.current
    Column(Modifier.fillMaxSize()) {
        HyleTopBar("Reply to all open", onBack = onBack)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { InfoText("One text, filled in per person. Saving makes drafts only: each one is still reviewed and held to send on its own.") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(s.macros, key = { it.name }) { m -> HyleChip(selected = m.body == s.template, onClick = { vm.setTemplate(m.body) }, label = m.name) }
                }
            }
            item { HyleField(s.template, vm::setTemplate, label = "Text for every reply", singleLine = false, modifier = Modifier.fillMaxWidth()) }
            if (s.previews.isEmpty()) item { Text("Nothing unanswered in this incident.", color = c.textMid) }
            items(s.previews, key = { it.first.sourceKey }) { (sig, r) ->
                val ch = ReplyChannels.of(sig)
                HyleCard(onClick = { onOpenReply(sig.sourceKey) }) {
                    Text("${ch.glyph} ${ReplyChannels.origin(sig)}", style = MaterialTheme.typography.labelMedium, color = c.textMid)
                    Text(r.text, style = MaterialTheme.typography.bodyMedium, color = c.textHigh)
                    if (r.unresolved.isNotEmpty()) Text("◌ Not filled: ${r.unresolved.joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            s.message?.let { m -> item { Text(m, style = MaterialTheme.typography.bodyMedium, color = c.textHigh) } }
            item { HyleButton("Save ${s.previews.count { it.second.unresolved.isEmpty() }} draft(s)", onClick = vm::saveDrafts, enabled = s.previews.any { it.second.unresolved.isEmpty() }) }
        }
    }
}
