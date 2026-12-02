package com.asoc.ping.ui.rooms

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.asystemofcells.hyle.cells.HyleChip

/** The origin: a to-do list of what needs the human (04-ROOMS-UX §3, Inbox). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxRoom(
    vm: InboxViewModel,
    headerDrag: Modifier,
    onOpenIncident: (String) -> Unit,
    onOpenReply: (String) -> Unit,
    onOverview: () -> Unit,
    onNewSignal: () -> Unit,
    onOpenProjects: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val inbox by vm.inbox.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val message by vm.message.collectAsState()
    LaunchedEffect(message) { message?.let { onMessage(it); vm.consumeMessage() } }
    InboxContent(inbox, syncing, System.currentTimeMillis(), headerDrag, onOpenIncident, onOpenReply, vm::syncNow, onOverview, onNewSignal, onOpenProjects, onSnooze = vm::snoozeDay)
}

/** Stateless Inbox (screenshots render it with fixed data). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxContent(
    inbox: Inbox?,
    syncing: Boolean,
    now: Long,
    headerDrag: Modifier,
    onOpenIncident: (String) -> Unit,
    onOpenReply: (String) -> Unit,
    onSync: () -> Unit,
    onOverview: () -> Unit,
    onNewSignal: () -> Unit,
    onOpenProjects: () -> Unit,
    onSnooze: (String) -> Unit = {},
) {
    var showQuiet by rememberSaveable { mutableStateOf(false) }
    fun open(t: InboxTarget) = when (t) {
        is InboxTarget.Incident -> onOpenIncident(t.id)
        is InboxTarget.Reply -> onOpenReply(t.sourceKey)
        InboxTarget.Sync -> onSync()
    }

    Column(Modifier.fillMaxSize()) {
        RoomHeader("Inbox", Room.INBOX.glyph, headerDrag) {
            HyleChip(selected = false, onClick = onOverview, label = "− Overview")
            HyleChip(selected = false, onClick = onNewSignal, label = "+ Signal")
        }
        PullToRefreshBox(isRefreshing = syncing, onRefresh = onSync, modifier = Modifier.weight(1f)) {
            val box = inbox
            LazyColumn(Modifier.fillMaxSize()) {
                if (box == null) return@LazyColumn
                if (box.isEmpty) {
                    item { RoomNote("Nothing needs you. Pull down to sync. If no source is connected yet, open Projects (◀) to add a GitHub repo or Play app, or Settings (▼) to add a mailbox.") }
                    item { HyleChip(selected = false, onClick = onOpenProjects, label = "◀ Open Projects", modifier = Modifier.padding(horizontal = 20.dp)) }
                }
                if (box.needsYou.isNotEmpty()) {
                    item { RoomSection("Needs you", box.needsYou.size) }
                    items(box.needsYou, key = { it.key }) { RoomLine(it.glyph, it.mark, it.app, it.text, InboxModel.age(now, it.at), { open(it.target) }) }
                }
                if (box.open.isNotEmpty()) {
                    item { RoomSection("Open", box.open.size) }
                    items(box.open, key = { it.key }) { item ->
                        val id = (item.target as? InboxTarget.Incident)?.id
                        RoomLine(item.glyph, item.mark, item.app, item.text, InboxModel.age(now, item.at), { open(item.target) },
                            onLongClick = id?.let { { onSnooze(it) } }, longClickLabel = "Snooze for a day")
                    }
                }
                if (box.snoozed > 0) item { RoomNote("◌ ${box.snoozed} snoozed. They come back by themselves.") }
                if (box.quiet.isNotEmpty()) {
                    item { RoomSection("Quiet", box.quiet.size) }
                    item { HyleChip(selected = showQuiet, onClick = { showQuiet = !showQuiet }, label = if (showQuiet) "Hide quiet" else "Show quiet", modifier = Modifier.padding(horizontal = 20.dp)) }
                    if (showQuiet) items(box.quiet, key = { it.key }) { RoomLine(it.glyph, it.mark, it.app, it.text, InboxModel.age(now, it.at), { open(it.target) }) }
                }
            }
        }
    }
}
