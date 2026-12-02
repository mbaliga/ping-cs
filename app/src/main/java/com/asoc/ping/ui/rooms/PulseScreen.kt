package com.asoc.ping.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.asoc.ping.ui.components.Marks
import com.asystemofcells.hyle.cells.HyleCard
import com.asystemofcells.hyle.cells.HyleChip
import com.asystemofcells.hyle.theme.LocalHyleColors

/** Z-out from the Inbox: the week as cells (04-ROOMS-UX §2). Back or "+ Inbox" returns. */
@Composable
fun PulseScreen(vm: PulseViewModel, onBack: () -> Unit, onOpenIncident: (String) -> Unit) {
    val p by vm.pulse.collectAsState()
    PulseContent(p, onBack, onOpenIncident)
}

/** Stateless Pulse (screenshots render it with fixed data). */
@Composable
fun PulseContent(p: Pulse?, onBack: () -> Unit, onOpenIncident: (String) -> Unit) {
    val c = LocalHyleColors.current
    Column(Modifier.fillMaxSize()) {
        RoomHeader("Pulse", "◎") { HyleChip(selected = false, onClick = onBack, label = "+ Inbox") }
        val pulse = p ?: return@Column
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("${pulse.total}", "signals in ${pulse.windowDays} days", Modifier.weight(1f))
                    Stat("${pulse.unanswered}", "unanswered", Modifier.weight(1f))
                    Stat("${pulse.openIncidents}", "open incidents", Modifier.weight(1f))
                }
            }
            if (pulse.total == 0) item { RoomNote("A quiet week: nothing arrived in the last ${pulse.windowDays} days.") }
            if (pulse.bySource.isNotEmpty()) item {
                HyleCard {
                    Text("By source", style = MaterialTheme.typography.labelLarge, color = c.textMid)
                    pulse.bySource.forEach { (t, n) -> val m = Marks.channel(t); Text("${m.glyph} ${m.label}  $n", style = MaterialTheme.typography.bodyLarge, color = c.textHigh) }
                    if (pulse.lowRatings > 0) Text("▼ ${pulse.lowRatings} rated 1–2 stars", style = MaterialTheme.typography.bodyMedium, color = c.textHigh)
                }
            }
            if (pulse.byProject.size > 1) item {
                HyleCard {
                    Text("By app", style = MaterialTheme.typography.labelLarge, color = c.textMid)
                    pulse.byProject.forEach { (name, n) -> Text("$name  $n", style = MaterialTheme.typography.bodyLarge, color = c.textHigh) }
                }
            }
            if (pulse.top.isNotEmpty()) {
                item { RoomSection("Busiest incidents this week") }
                items(pulse.top, key = { it.incident.id }) { t ->
                    val m = Marks.status(t.incident.status)
                    RoomLine(m.glyph, m.label, "${t.signalsInWindow} signal(s)", t.incident.title, null, { onOpenIncident(t.incident.id) })
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    val c = LocalHyleColors.current
    HyleCard(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = c.textHigh)
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.textMid)
    }
}
