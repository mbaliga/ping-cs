package com.asoc.ping.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asoc.ping.domain.model.Incident
import com.asoc.ping.domain.model.IncidentStatus
import com.asoc.ping.domain.model.Severity
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.ui.components.Marks
import com.asoc.ping.ui.components.ProvenanceBadge
import com.asoc.ping.ui.components.SeverityTag
import com.asoc.ping.ui.components.StatusTag
import com.asoc.ping.ui.dashboard.Filters
import com.asoc.ping.ui.dashboard.HomeState
import com.asoc.ping.ui.dashboard.HomeViewModel
import com.asoc.ping.ui.dashboard.SortOrder
import com.asystemofcells.hyle.cells.HyleCard
import com.asystemofcells.hyle.cells.HyleChip
import com.asystemofcells.hyle.theme.LocalHyleColors

/** North room: incidents per project, filters as a disclosure, swipe to acknowledge or dismiss (with undo). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncidentsRoom(vm: HomeViewModel, headerDrag: Modifier, onOpenIncident: (String) -> Unit, onNewSignal: () -> Unit) {
    val s by vm.state.collectAsState()
    val actions = remember(vm) {
        IncidentsActions(
            select = vm::select, toggleStatus = vm::toggleStatus, toggleSeverity = vm::toggleSeverity, toggleChannel = vm::toggleChannel,
            setSort = vm::setSort, sync = vm::syncNow, refreshDigest = vm::refreshDigest, setStatus = vm::setStatus,
            undo = vm::undo, clearUndo = vm::clearUndo, consumeMessage = vm::consumeMessage,
        )
    }
    IncidentsContent(s, actions, headerDrag, onOpenIncident, onNewSignal)
}

/** What the Incidents room can ask of its view model (lets screenshots render it with fixed data). */
class IncidentsActions(
    val select: (String) -> Unit,
    val toggleStatus: (IncidentStatus) -> Unit,
    val toggleSeverity: (Severity) -> Unit,
    val toggleChannel: (SignalType) -> Unit,
    val setSort: (SortOrder) -> Unit,
    val sync: () -> Unit,
    val refreshDigest: () -> Unit,
    val setStatus: (Incident, IncidentStatus, String) -> Unit,
    val undo: () -> Unit,
    val clearUndo: () -> Unit,
    val consumeMessage: () -> Unit,
) {
    companion object {
        val None = IncidentsActions({}, {}, {}, {}, {}, {}, {}, { _, _, _ -> }, {}, {}, {})
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncidentsContent(s: HomeState, viewModel: IncidentsActions, headerDrag: Modifier, onOpenIncident: (String) -> Unit, onNewSignal: () -> Unit, filtersOpen: Boolean = false) {
    val snackbar = remember { SnackbarHostState() }
    var showFilters by rememberSaveable { mutableStateOf(filtersOpen) }
    val c = LocalHyleColors.current

    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }
    LaunchedEffect(s.undo) {
        val u = s.undo ?: return@LaunchedEffect
        val r = snackbar.showSnackbar(u.label, actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) viewModel.undo() else viewModel.clearUndo()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            RoomHeader("Incidents", Room.INCIDENTS.glyph, headerDrag) {
                HyleChip(selected = showFilters, onClick = { showFilters = !showFilters }, label = if (showFilters) "Hide filters" else "Filter")
                HyleChip(selected = false, onClick = onNewSignal, label = "+ Signal")
            }
            LazyRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(s.projects, key = { it.id }) { p -> HyleChip(selected = p.id == s.selected?.id, onClick = { viewModel.select(p.id) }, label = p.name) }
            }
            PullToRefreshBox(isRefreshing = s.syncing, onRefresh = viewModel.sync, modifier = Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (showFilters) item { FilterPanel(s.filters, viewModel) }
                    item { DigestBlock(s, viewModel) }
                    item {
                        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Severity.entries.reversed().forEach { sev ->
                                Column {
                                    Text("${s.severityCounts[sev] ?: 0}", style = MaterialTheme.typography.headlineSmall, color = c.textHigh)
                                    SeverityTag(sev)
                                }
                            }
                        }
                    }
                    if (s.incidents.isEmpty()) item {
                        Text(
                            "No incidents match. Next: add a GitHub repo or Play app to a project (Projects ◀) or a mailbox (Settings ▼), then pull down to sync. You can also add a signal by hand.",
                            style = MaterialTheme.typography.bodyMedium, color = c.textMid, modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                    items(s.incidents, key = { it.id }) { inc -> SwipeRow(inc, onOpenIncident, viewModel) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun DigestBlock(s: HomeState, vm: IncidentsActions) {
    val c = LocalHyleColors.current
    when {
        s.digest != null -> HyleCard {
            Text(s.digest, style = MaterialTheme.typography.bodyLarge, color = c.textHigh)
            s.digestProvenance?.let { ProvenanceBadge(it.first, it.second, Modifier.padding(top = 4.dp)) }
        }
        s.aiConfigured && s.selected != null -> HyleChip(selected = false, onClick = vm.refreshDigest, label = "Write this week's digest")
        else -> Unit
    }
}

@Composable
private fun FilterPanel(f: Filters, vm: IncidentsActions) {
    val c = LocalHyleColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Status", style = MaterialTheme.typography.labelMedium, color = c.textMid)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(IncidentStatus.entries.toList()) { st -> val m = Marks.status(st); HyleChip(selected = st in f.statuses, onClick = { vm.toggleStatus(st) }, label = "${m.glyph} ${m.label}") }
        }
        Text("Severity", style = MaterialTheme.typography.labelMedium, color = c.textMid)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Severity.entries.reversed()) { sev -> val m = Marks.severity(sev); HyleChip(selected = sev in f.severities, onClick = { vm.toggleSeverity(sev) }, label = "${m.glyph} ${m.label}") }
        }
        Text("Source", style = MaterialTheme.typography.labelMedium, color = c.textMid)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SignalType.entries.toList()) { t -> val m = Marks.channel(t); HyleChip(selected = t in f.channels, onClick = { vm.toggleChannel(t) }, label = "${m.glyph} ${m.label}") }
        }
        Text("Sort by", style = MaterialTheme.typography.labelMedium, color = c.textMid)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SortOrder.entries.toList()) { o -> HyleChip(selected = f.sort == o, onClick = { vm.setSort(o) }, label = o.label) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(inc: Incident, onOpen: (String) -> Unit, vm: IncidentsActions) {
    val c = LocalHyleColors.current
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> { vm.setStatus(inc, IncidentStatus.ACKNOWLEDGED, "Acknowledged"); true }
                SwipeToDismissBoxValue.EndToStart -> { vm.setStatus(inc, IncidentStatus.DISMISSED, "Dismissed"); true }
                else -> false
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val dir = state.dismissDirection
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd) {
                when (dir) {
                    SwipeToDismissBoxValue.StartToEnd -> Text("◐ Acknowledge", style = MaterialTheme.typography.labelLarge, color = c.textHigh)
                    SwipeToDismissBoxValue.EndToStart -> Text("✕ Dismiss", style = MaterialTheme.typography.labelLarge, color = c.textHigh)
                    else -> Unit
                }
            }
        },
    ) {
        HyleCard(onClick = { onOpen(inc.id) }) {
            Text(inc.title, style = MaterialTheme.typography.titleMedium, color = c.textHigh, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) { SeverityTag(inc.severity); StatusTag(inc.status) }
            if (inc.summary.isNotBlank()) Text(inc.summary, style = MaterialTheme.typography.bodySmall, color = c.textMid, maxLines = 2)
        }
    }
}
