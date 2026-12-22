package com.asoc.ping.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.asoc.ping.domain.model.SourceKind
import com.asoc.ping.ui.projects.ProjectsViewModel
import com.asystemofcells.hyle.cells.HyleButton
import com.asystemofcells.hyle.cells.HyleCard
import com.asystemofcells.hyle.cells.HyleChip
import com.asystemofcells.hyle.cells.HyleField
import com.asystemofcells.hyle.theme.LocalHyleColors

/** West room: one cell per app with its sources' connection marks and unanswered count. */
@Composable
fun ProjectsRoom(vm: ProjectsViewModel, headerDrag: Modifier, onOpenProject: (String) -> Unit) {
    val rows by vm.rows.collectAsState()
    ProjectsContent(rows, headerDrag, onOpenProject, onCreate = { name -> vm.create(name, onOpenProject) })
}

/** Stateless Projects (screenshots render it with fixed data). */
@Composable
fun ProjectsContent(rows: List<ProjectRow>, headerDrag: Modifier, onOpenProject: (String) -> Unit, onCreate: (String) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    val c = LocalHyleColors.current
    Column(Modifier.fillMaxSize()) {
        RoomHeader("Projects", Room.PROJECTS.glyph, headerDrag) { HyleChip(selected = false, onClick = { creating = true }, label = "+ Project") }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (rows.none { it.project.id != "inbox" }) item { RoomNote("No projects yet. Next: tap + Project and name it after your app.") }
            items(rows, key = { it.project.id }) { row ->
                HyleCard(onClick = { onOpenProject(row.project.id) }) {
                    Text(row.project.name, style = MaterialTheme.typography.titleMedium, color = c.textHigh)
                    Text(
                        if (row.unanswered == 0) "Nothing unanswered" else "${row.unanswered} unanswered",
                        style = MaterialTheme.typography.bodySmall, color = c.textMid,
                    )
                    if (row.sources.isEmpty()) Text("No sources. Open to add a GitHub repo, a Play app or a mail filter.", style = MaterialTheme.typography.bodySmall, color = c.textMid)
                    row.sources.forEach { s ->
                        val kind = when (s.kind) { SourceKind.GITHUB_REPO -> "◉ GitHub"; SourceKind.PLAY_PACKAGE -> "★ Play"; SourceKind.MAILBOX_FILTER -> "✉ Mail" }
                        Text("$kind ${s.value} · ${s.mark.glyph} ${s.mark.label}", style = MaterialTheme.typography.bodyMedium, color = c.textHigh, modifier = Modifier.padding(top = 6.dp))
                        s.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        com.asystemofcells.hyle.cells.HyleFocusLens(visible = true, onDismiss = { creating = false }) {
            com.asystemofcells.hyle.cells.HyleLensHeading("New project")
            HyleField(value = name, onValueChange = { name = it }, label = "Name, e.g. Fotoz", modifier = Modifier.fillMaxWidth())
            com.asystemofcells.hyle.cells.HyleLensActions {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    HyleButton("Cancel", onClick = { creating = false }, secondary = true)
                    HyleButton("Create", onClick = { creating = false; onCreate(name) }, enabled = name.isNotBlank())
                }
            }
        }
    }
}
