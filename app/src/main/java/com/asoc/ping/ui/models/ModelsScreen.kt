package com.asoc.ping.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asoc.ping.data.ai.AsomStatus
import com.asoc.ping.data.ai.ModelCatalogue
import com.asoc.ping.domain.ai.ProviderPreset
import com.asoc.ping.ui.components.HyleTopBar
import com.asoc.ping.ui.components.InfoText
import com.asoc.ping.ui.rooms.RoomSection
import com.asoc.ping.ui.settings.AiSection
import com.asoc.ping.ui.settings.SettingsViewModel
import com.asoc.ping.ui.theme.LocalProvenanceColors
import com.asystemofcells.hyle.cells.HyleButton
import com.asystemofcells.hyle.cells.HyleCard
import com.asystemofcells.hyle.theme.LocalHyleColors

/**
 * The Models room (04-ROOMS-UX §5, scoped by the execution brief): Ping points at ASOM for on-device
 * models instead of bundling a runtime. Shelves: what this phone's ASOM serves, the catalogue as a
 * reference (installs happen in ASOM), bring-your-own via ASOM, and cloud providers (BYOK) as watched
 * objects. Provenance everywhere: ◉ on-device (radium) · ◌ cloud (cyan), glyph + word.
 */
@Composable
fun ModelsScreen(vm: ModelsViewModel, settings: SettingsViewModel, onBack: () -> Unit) {
    val s by vm.ui.collectAsState()
    val settingsUi by settings.uiState.collectAsState()
    ModelsContent(s, onBack, vm::checkAsom, vm::useAsomModel) { AiSection(settingsUi, settings) }
}

@Composable
fun ModelsContent(s: ModelsUi, onBack: () -> Unit, onCheckAsom: () -> Unit, onUseAsom: (String) -> Unit, cloudShelf: @Composable () -> Unit) {
    val c = LocalHyleColors.current
    val prov = LocalProvenanceColors.current
    Column(Modifier.fillMaxSize()) {
        HyleTopBar("Models", onBack = onBack)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                HyleCard {
                    Text("Now drafting and triaging with", style = MaterialTheme.typography.labelLarge, color = c.textMid)
                    val p = s.activePreset
                    when {
                        p == null -> Text("○ AI is off", style = MaterialTheme.typography.titleMedium, color = c.textHigh)
                        p.local -> Text("◉ On this phone · ${p.label} · ${s.activeModel.orEmpty()}", style = MaterialTheme.typography.titleMedium, color = prov.local)
                        else -> Text("◌ Cloud · ${p.label} · ${s.activeModel.orEmpty()}", style = MaterialTheme.typography.titleMedium, color = prov.cloud)
                    }
                    InfoText("AI only suggests. Nothing is applied or sent until you accept it.")
                }
            }
            s.message?.let { m -> item { Text(m, style = MaterialTheme.typography.bodyMedium, color = c.textHigh) } }

            item { RoomSection("◉ On this phone (ASOM)") }
            item {
                HyleCard {
                    when (val a = s.asom) {
                        null -> Text("Not checked yet.", style = MaterialTheme.typography.bodyMedium, color = c.textMid)
                        is AsomStatus.Unreachable -> Text("✕ ${a.message}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        AsomStatus.NoModels -> Text("◌ ASOM is running but has no model yet. Add one in ASOM.", style = MaterialTheme.typography.bodyMedium, color = c.textHigh)
                        is AsomStatus.Ready -> Text("✓ ASOM serves ${a.models.size} model(s).", style = MaterialTheme.typography.bodyMedium, color = c.textHigh)
                    }
                    HyleButton(if (s.checking) "Checking…" else "Check ASOM", onClick = onCheckAsom, enabled = !s.checking, secondary = true, modifier = Modifier.padding(top = 8.dp))
                    InfoText("Ping asks ASOM at 127.0.0.1 on this phone only. Nothing leaves the device.")
                }
            }
            (s.asom as? AsomStatus.Ready)?.models?.let { models ->
                items(models, key = { "asom:$it" }) { id ->
                    val active = s.activePreset == ProviderPreset.ASOM && s.activeModel == id
                    HyleCard(onClick = { onUseAsom(id) }, selected = active) {
                        Text("◉ $id", style = MaterialTheme.typography.titleMedium, color = c.textHigh)
                        Text(if (active) "✓ In use" else "Tap to use for every AI task", style = MaterialTheme.typography.bodySmall, color = c.textMid)
                    }
                }
            }

            item { RoomSection("Catalogue") }
            item { InfoText("Models known to work well with ASOM, sized for phones. Install one in ASOM; it then appears under On this phone.") }
            val recommended = ModelCatalogue.defaultFor(s.catalogue, s.deviceRamMb)
            items(s.catalogue.models, key = { "cat:${it.id}" }) { m ->
                val fit = ModelCatalogue.fit(m.minRamMb, s.deviceRamMb)
                HyleCard(selected = m.id == recommended?.id) {
                    Text(m.name + if (m.id == recommended?.id) "  · recommended for this phone" else "", style = MaterialTheme.typography.titleMedium, color = c.textHigh)
                    Text("${m.tshirt} · ${m.params} ${m.quant} · ${ModelCatalogue.size(m.approxBytes)}", style = MaterialTheme.typography.bodySmall, color = c.textMid)
                    Text("${fit.glyph} ${fit.label}", style = MaterialTheme.typography.bodyMedium, color = c.textHigh)
                    Text((if (m.permissive && !m.gated) "✓ ${m.licence}" else "◌ ${m.licence}: check the licence before use") + " · for ${m.tasks.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = c.textMid)
                    if (m.notes.isNotBlank()) Text(m.notes, style = MaterialTheme.typography.bodySmall, color = c.textMid)
                }
            }

            item { RoomSection("Bring your own") }
            item { InfoText("Any GGUF model you add in ASOM (from a URL or a file) is listed under On this phone after Check ASOM. Ping never runs model files itself.") }

            item { RoomSection("◌ Cloud (bring your own key)") }
            item { cloudShelf() }
        }
    }
}
