package com.asoc.ping.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asystemofcells.hyle.cells.HyleButton
import com.asystemofcells.hyle.cells.HyleCard
import com.asystemofcells.hyle.cells.HyleChip
import com.asystemofcells.hyle.theme.LocalHyleColors

/**
 * Review & send (04-ROOMS-UX §4): a sheet with where it goes, the exact text, its length, whether it
 * is public, and a hold-to-confirm Send. [firstTime] shows the "public and permanent" note in full;
 * afterwards it sits behind the ⓘ chip. [extra] slots content such as the edit diff.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSheet(
    title: String,
    destination: String,
    exactText: String,
    counter: String?,
    visibility: String,
    firstTime: Boolean,
    confirmLabel: String,
    effect: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val c = LocalHyleColors.current
    var showNote by rememberSaveable { mutableStateOf(firstTime) }
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.raised) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.textHigh)
            Text("Goes to: $destination", style = MaterialTheme.typography.labelLarge, color = c.textHigh)
            extra()
            Text("Exact text that will be posted:", style = MaterialTheme.typography.labelLarge, color = c.textMid)
            HyleCard { Text(exactText, style = MaterialTheme.typography.bodyLarge, color = c.textHigh) }
            counter?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = c.textMid) }
            if (showNote) Text(visibility, style = MaterialTheme.typography.bodyMedium, color = c.textHigh)
            else HyleChip(selected = false, onClick = { showNote = true }, label = "ⓘ Who can see this")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HoldToConfirm(confirmLabel, effect, onConfirm = onConfirm, modifier = Modifier.weight(1f))
                HyleButton("Cancel", onClick = onCancel, secondary = true)
            }
        }
    }
}
