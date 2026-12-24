package dev.idefix.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.FilePlus
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SearchX
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.SearchCommand
import dev.idefix.app.domain.model.SearchMode
import dev.idefix.app.domain.model.SearchResult
import dev.idefix.app.ui.components.ButtonStyle
import dev.idefix.app.ui.components.EmptyState
import dev.idefix.app.ui.components.ErrorState
import dev.idefix.app.ui.components.Gutter
import dev.idefix.app.ui.components.ListRow
import dev.idefix.app.ui.components.LoadingState
import dev.idefix.app.ui.components.Pill
import dev.idefix.app.ui.components.SearchField
import dev.idefix.app.ui.components.SectionTitle
import dev.idefix.app.ui.components.count
import dev.idefix.app.ui.components.highlightMarkers
import dev.idefix.app.ui.components.highlightTerms
import dev.idefix.app.ui.components.relativeTime
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Small
import dev.idefix.app.ui.theme.Strong
import dev.idefix.app.ui.theme.poster

@Composable
fun SearchScreen(
    state: SearchUiState,
    viewModel: SearchViewModel,
    onOpen: (note: NoteRef, line: Int?) -> Unit,
    onCreate: (String) -> Unit,
    focusRequested: Boolean = false,
    onFocused: () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val field = remember { FocusRequester() }
    val results = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var fieldFocused by remember { mutableStateOf(false) }

    LaunchedEffect(focusRequested) {
        if (focusRequested) {
            viewModel.rearmCommand()
            field.requestFocus()
            keyboard?.show()
            onFocused()
        }
    }

    val openResult = { result: SearchResult ->
        focus.clearFocus()
        onOpen(result, result.line)
    }
    val create = {
        val name = state.newNoteName
        if (name.isNotBlank()) {
            focus.clearFocus()
            viewModel.resetFilter()
            onCreate(name)
        }
    }

    Column(Modifier.fillMaxSize().background(LocalPalette.current.background).statusBarsPadding()) {
        Row(Modifier.padding(start = Gutter, end = 8.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notes", Modifier.weight(1f), style = poster(48.sp))
            actions()
        }
        SearchField(
            state.query,
            state.placeholder,
            viewModel::setQuery,
            onClear = {
                viewModel.resetFilter()
                field.requestFocus()
            },
            Modifier.padding(horizontal = Gutter).focusRequester(field).onFocusChanged { fieldFocused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    when {
                        event.type != KeyEventType.KeyDown -> false
                        event.key == Key.Backspace && state.query.isEmpty() -> {
                            viewModel.resetFilter()
                            true
                        }
                        event.key == Key.Escape || event.key == Key.DirectionDown -> {
                            keyboard?.hide()
                            results.requestFocus()
                            true
                        }
                        else -> false
                    }
                },
            revision = state.commandRevision,
            onSubmit = {
                when {
                    state.creatingNote -> create()
                    state.searchedQuery == state.query.trim() && !state.isSearching -> state.selectedResult?.let(openResult)
                    else -> viewModel.submit()
                }
            },
        )
        Commands(state, viewModel)
        Box(
            Modifier.fillMaxSize().focusRequester(results).focusable().onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || fieldFocused) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> viewModel.moveSelection(1)
                    Key.DirectionUp -> if (state.selectedIndex == 0) field.requestFocus() else viewModel.moveSelection(-1)
                    Key.Enter, Key.NumPadEnter -> state.selectedResult?.let(openResult)
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
        ) {
            when {
                state.creatingNote -> NewNote(state.newNoteName, create)
                state.query.isBlank() -> RecentNotes(state) { onOpen(it, null) }
                state.error != null -> ErrorState(state.error)
                state.results.isNotEmpty() -> Results(state, openResult)
                state.searchedQuery != state.query.trim() -> LoadingState()
                else -> EmptyState(Lucide.SearchX, "No matches", "Try a shorter query, or search another way with the chips above.")
            }
        }
    }
}

@Composable
private fun Commands(state: SearchUiState, viewModel: SearchViewModel) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 10.dp),
    Arrangement.spacedBy(8.dp),
) {
    val chip = @Composable { label: String, hint: Char?, active: Boolean, onClick: () -> Unit ->
        Pill(label, onClick, style = if (active) ButtonStyle.PRIMARY else ButtonStyle.OUTLINE, hint = hint?.toString())
    }
    val searching = !state.creatingNote && !state.prefixOnly
    SearchMode.entries.forEach { mode ->
        val key = SearchCommand.entries.firstOrNull { it.mode == mode }?.key
        chip(mode.label, key, searching && state.mode == mode) { viewModel.setMode(mode) }
    }
    listOf(SearchCommand.MODUL, SearchCommand.NEW_NOTE).forEach { command ->
        chip(command.label, command.key, state.activeCommand == command) { viewModel.applyCommand(command) }
    }
}

@Composable
private fun NewNote(name: String, onCreate: () -> Unit) = Column(Modifier.padding(horizontal = 8.dp)) {
    ListRow(
        title = { Text(if (name.isBlank()) "Type a title" else "$name.md", style = Strong) },
        subtitle = "Create in the vault root",
        icon = Lucide.FilePlus,
        onClick = onCreate,
    )
}

@Composable
private fun RecentNotes(state: SearchUiState, onOpen: (NoteRef) -> Unit) {
    if (state.recentFiles.isEmpty()) {
        return EmptyState(Lucide.History, "No recent notes", "Notes you open appear here.")
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp)) {
        item { SectionTitle("Recent", Modifier.padding(horizontal = 8.dp)) }
        items(state.recentFiles, key = { it.fileId }) { note ->
            NoteRow(note, { onOpen(note) }, Modifier.animateItem(), timestamp = note.openedAt)
        }
    }
}

@Composable
private fun Results(state: SearchUiState, onOpen: (SearchResult) -> Unit) {
    val color = LocalPalette.current.tint
    val list = rememberSaveable(state.searchedQuery, state.mode, saver = LazyListState.Saver) { LazyListState() }
    LaunchedEffect(state.selectedIndex) {
        val visible = list.layoutInfo.visibleItemsInfo
        if (visible.isNotEmpty() && visible.none { it.index == state.selectedIndex }) list.animateScrollToItem(state.selectedIndex)
    }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(horizontal = 8.dp)) {
        itemsIndexed(
            state.results,
            key = { _, result -> "${result.fileId}:${result.line}" },
            contentType = { _, _ -> "result" },
        ) { index, result ->
            NoteRow(
                result,
                { onOpen(result) },
                query = state.searchedQuery.takeIf { state.mode == SearchMode.FILENAME },
                selected = index == state.selectedIndex,
                timestamp = result.lastModified,
                line = result.line,
            ) {
                result.snippet?.let {
                    Text(highlightMarkers(it, color), style = Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item {
            Text(
                "${count(state.results.size, "result")} in ${state.durationMs} ms",
                Modifier.padding(16.dp),
                LocalPalette.current.muted,
                style = Small,
            )
        }
    }
}

@Composable
fun NoteRow(
    note: NoteRef,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    query: String? = null,
    selected: Boolean = false,
    timestamp: Long? = null,
    line: Int? = null,
    detail: @Composable () -> Unit = {},
) = ListRow(
    title = {
        Text(
            highlightTerms(note.filename, query.orEmpty(), LocalPalette.current.tint),
            style = Strong,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    },
    subtitle = note.folder.ifEmpty { "Vault root" } + line?.let { ", line $it" }.orEmpty(),
    icon = Lucide.FileText,
    onClick = onClick,
    modifier = modifier,
    selected = selected,
    trailing = timestamp?.let { remember(it) { relativeTime(it) } },
    detail = detail,
)
