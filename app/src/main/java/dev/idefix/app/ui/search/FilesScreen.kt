package dev.idefix.app.ui.search

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Files
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.SearchX
import dev.idefix.app.domain.model.IndexedNote
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.repository.SearchRepository
import dev.idefix.app.ui.components.EmptyState
import dev.idefix.app.ui.components.IconAction
import dev.idefix.app.ui.components.LoadingState
import dev.idefix.app.ui.components.NameDialog
import dev.idefix.app.ui.components.Page
import dev.idefix.app.ui.components.SearchField
import dev.idefix.app.ui.components.bleed
import dev.idefix.app.ui.components.count
import dev.idefix.app.ui.components.wide

@Composable
fun FilesScreen(
    search: SearchRepository,
    indexed: Any,
    onOpen: (NoteRef) -> Unit,
    onCreate: (String) -> Unit,
    onBack: () -> Unit,
) {
    val notes by produceState<List<IndexedNote>?>(null, indexed) { value = search.notes() }
    var filter by rememberSaveable { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }
    val visible = remember(notes, filter) {
        notes.orEmpty().filter { it.relativePath.contains(filter.trim(), ignoreCase = true) }
    }
    Page(
        "All notes",
        meta = notes?.let { count(it.size, "note") },
        onBack = onBack,
        actions = { IconAction(Lucide.Plus, "New note", { naming = true }) },
    ) {
        wide {
            SearchField(
                filter,
                "Filter by name or folder",
                {
                    filter = it
                    it
                },
                { filter = "" },
                Modifier.padding(bottom = 10.dp),
            )
        }
        when {
            notes == null -> wide { LoadingState() }
            notes.isNullOrEmpty() -> wide { EmptyState(Lucide.Files, "No notes", "The vault has no Markdown files.") }
            visible.isEmpty() -> wide { EmptyState(Lucide.SearchX, "No matches", "Try a shorter filter.") }
        }
        items(visible, key = { it.fileId }) { note ->
            NoteRow(note, { onOpen(note) }, Modifier.bleed(8.dp), query = filter, timestamp = note.lastModified)
        }
    }
    if (naming) {
        NameDialog(
            "New note",
            "File name",
            onCreate,
            onDismiss = { naming = false },
            hint = "Add an existing folder in front to create the note there, for example Projects/Plan.",
        )
    }
}
