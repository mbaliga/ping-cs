package com.asoc.ping.ui.rooms

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asystemofcells.hyle.theme.LocalHyleColors

/**
 * A room's title line: the room's glyph and name, with its actions trailing. It wraps rather than
 * squeezing: at large font scales the actions drop below the title instead of crushing it.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RoomHeader(title: String, glyph: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    val c = LocalHyleColors.current
    androidx.compose.foundation.layout.FlowRow(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.padding(end = 12.dp).semantics(mergeDescendants = true) { heading() }, verticalAlignment = Alignment.CenterVertically) {
            Text(glyph, style = MaterialTheme.typography.titleLarge, color = c.violet)
            Text("  $title", style = MaterialTheme.typography.headlineMedium, color = c.textHigh, maxLines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

/** A section label; shown only when the section has lines (04-ROOMS-UX §3). */
@Composable
fun RoomSection(title: String, count: Int? = null, modifier: Modifier = Modifier) {
    val c = LocalHyleColors.current
    Text(
        title + (count?.let { "  ·  $it" } ?: ""),
        style = MaterialTheme.typography.labelLarge,
        color = c.textMid,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp).semantics { heading() },
    )
}

/**
 * One line: mark (glyph + word) · app · text · age. The mark's word is always present (rule 9), and
 * TalkBack reads the line as one sentence.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RoomLine(glyph: String, mark: String, app: String, text: String, trailing: String?, onClick: (() -> Unit)?, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, longClickLabel: String? = null) {
    val c = LocalHyleColors.current
    val said = listOfNotNull(mark, app, text, trailing).joinToString(", ")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(
                if (onClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = longClickLabel)
                else Modifier,
            )
            .clearAndSetSemantics {
                contentDescription = said
                if (onClick != null) { role = Role.Button; onClick(action = { onClick(); true }) }
                if (onLongClick != null) onLongClick(label = longClickLabel) { onLongClick(); true }
            }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(glyph, style = MaterialTheme.typography.titleMedium, color = c.violet, modifier = Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = c.textHigh, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$mark · $app", style = MaterialTheme.typography.bodySmall, color = c.textMid, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium, color = c.textMid, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Plain explanatory copy in a room (used for empty states that name the next action). */
@Composable
fun RoomNote(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalHyleColors.current.textMid, modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp))
}
