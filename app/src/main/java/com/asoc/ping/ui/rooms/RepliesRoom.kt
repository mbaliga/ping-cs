package com.asoc.ping.ui.rooms

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import com.asystemofcells.hyle.cells.HyleTabBar
import com.asystemofcells.hyle.cells.HyleTabSpec
import java.text.DateFormat
import java.util.Date

/** East room: drafts · sent · failed (04-ROOMS-UX §3, Replies). */
@Composable
fun RepliesRoom(vm: RepliesViewModel, headerDrag: Modifier, onOpenReply: (String) -> Unit, onOpenIncident: (String) -> Unit) {
    val r by vm.replies.collectAsState()
    RepliesContent(r, headerDrag, onOpenReply, onOpenIncident)
}

/** Stateless Replies (screenshots render it with fixed data). */
@Composable
fun RepliesContent(r: Replies?, headerDrag: Modifier, onOpenReply: (String) -> Unit, onOpenIncident: (String) -> Unit, initialTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    Column(Modifier.fillMaxSize()) {
        RoomHeader("Replies", Room.REPLIES.glyph, headerDrag)
        val replies = r
        val counts = listOf(replies?.drafts?.size ?: 0, replies?.sent?.size ?: 0, replies?.failed?.size ?: 0)
        HyleTabBar(
            tabs = listOf(
                HyleTabSpec("${ReplyMark.DRAFT.glyph} Drafts ${counts[0]}") { t -> drawCircle(t, radius = size.minDimension * 0.35f, style = Stroke(size.minDimension * 0.08f)) },
                HyleTabSpec("${ReplyMark.SENT.glyph} Sent ${counts[1]}") { t -> drawCircle(t, radius = size.minDimension * 0.35f) },
                HyleTabSpec("${ReplyMark.FAILED.glyph} Failed ${counts[2]}") { t ->
                    drawLine(t, androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.2f), androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.8f), strokeWidth = size.width * 0.1f)
                    drawLine(t, androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.2f), androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.8f), strokeWidth = size.width * 0.1f)
                },
            ),
            selected = tab, onSelect = { tab = it },
        )
        val list = when (tab) { 0 -> replies?.drafts; 1 -> replies?.sent; else -> replies?.failed }.orEmpty()
        LazyColumn(Modifier.weight(1f)) {
            if (replies != null && list.isEmpty()) item {
                RoomNote(when (tab) {
                    0 -> "No drafts. A reply you start (or an AI draft you accept) waits here until you send it."
                    1 -> "Nothing sent yet. Every reply, comment, created issue and mail hand-off is logged here, newest first."
                    else -> "No failed sends."
                })
            }
            items(list, key = { it.key }) { item ->
                val where = item.destination?.let { " → $it" }.orEmpty() + (item.httpStatus?.takeIf { item.mark == ReplyMark.FAILED }?.let { " · HTTP $it" }.orEmpty())
                RoomLine(
                    glyph = item.mark.glyph, mark = item.mark.label, app = fmt.format(Date(item.at)) + where,
                    text = item.title + if (item.text.isNotBlank()) " — ${item.text}" else "",
                    trailing = if (item.mark == ReplyMark.FAILED) "Retry" else null,
                    onClick = {
                        when {
                            item.sourceKey != null -> onOpenReply(item.sourceKey)
                            item.incidentId != null -> onOpenIncident(item.incidentId)
                        }
                    },
                )
            }
        }
    }
}
