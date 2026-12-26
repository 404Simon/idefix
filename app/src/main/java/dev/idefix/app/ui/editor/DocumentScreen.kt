package dev.idefix.app.ui.editor

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Save
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import dev.idefix.app.domain.model.DocumentMode
import dev.idefix.app.ui.components.BottomSheet
import dev.idefix.app.ui.components.ButtonStyle
import dev.idefix.app.ui.components.ConfirmDialog
import dev.idefix.app.ui.components.EmptyState
import dev.idefix.app.ui.components.ErrorState
import dev.idefix.app.ui.components.IconAction
import dev.idefix.app.ui.components.Line
import dev.idefix.app.ui.components.LoadingState
import dev.idefix.app.ui.components.NameDialog
import dev.idefix.app.ui.components.SearchField
import dev.idefix.app.ui.components.SheetAction
import dev.idefix.app.ui.components.Spinner
import dev.idefix.app.ui.components.count
import dev.idefix.app.ui.components.facts
import dev.idefix.app.ui.theme.Label
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Mono
import dev.idefix.app.ui.theme.Strong
import dev.idefix.app.util.MarkdownLines

private enum class NoteDialog { ACTIONS, RENAME, DELETE }

@Composable
fun DocumentScreen(state: DocumentUiState, viewModel: DocumentViewModel) {
    var dialog by remember { mutableStateOf<NoteDialog?>(null) }
    Column(
        Modifier.fillMaxSize().background(LocalPalette.current.background).statusBarsPadding().navigationBarsPadding(),
    ) {
        if (state.isOpen) TopBar(state, viewModel) { dialog = NoteDialog.ACTIONS }
        state.find?.let { FindBar(it, viewModel) }
        Box(Modifier.weight(1f)) { Content(state, viewModel) }
        if (state.mode == DocumentMode.SOURCE && state.file != null) StatusBar(state)
    }
    val file = state.file ?: return
    when (dialog) {
        NoteDialog.ACTIONS -> BottomSheet({ dialog = null }) { close ->
            Line(file.relativePath, Modifier.padding(24.dp, 8.dp), LocalPalette.current.muted, Label)
            SheetAction(Lucide.Search, "Find in note") { close(viewModel::showFind) }
            SheetAction(Lucide.Pencil, "Rename") { close { dialog = NoteDialog.RENAME } }
            SheetAction(Lucide.Trash2, "Delete", LocalPalette.current.danger) { close { dialog = NoteDialog.DELETE } }
        }
        NoteDialog.RENAME -> NameDialog("Rename note", "File name", viewModel::rename, { dialog = null }, file.filename)
        NoteDialog.DELETE -> ConfirmDialog(
            "Delete note?",
            "${file.filename} is deleted from the vault. This cannot be undone.",
            "Delete",
            onConfirm = {
                dialog = null
                viewModel.delete()
            },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

@Composable
fun DocumentDialogs(viewModel: DocumentViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.confirmLeave) {
        ConfirmDialog(
            "Unsaved changes",
            "Save your changes to ${state.file?.filename}?",
            "Save",
            onConfirm = viewModel::saveAndLeave,
            onDismiss = viewModel::stay,
            alternative = "Discard",
            onAlternative = viewModel::discardAndLeave,
        )
    }
    if (state.conflictingContent != null) {
        ConfirmDialog(
            "Changed on disk",
            "Another app changed this note. Reload it and lose your edits, or overwrite the other version.",
            "Reload",
            onConfirm = viewModel::reloadConflict,
            onDismiss = viewModel::dismissConflict,
            alternative = "Overwrite",
            onAlternative = viewModel::overwriteConflict,
        )
    }
}

@Composable
private fun TopBar(state: DocumentUiState, viewModel: DocumentViewModel, onMore: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val file = state.file
    IconAction(Lucide.ArrowLeft, "Close note", viewModel::close)
    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
        Line(file?.filename.orEmpty(), style = Strong)
        if (!file?.folder.isNullOrEmpty()) Line(file.folder, color = LocalPalette.current.muted, style = Label)
    }
    if (file == null) return@Row
    when {
        state.isSaving -> Spinner(Modifier.padding(12.dp))
        state.isDirty -> IconAction(Lucide.Save, "Save", viewModel::save, style = ButtonStyle.PRIMARY)
    }
    if (state.mode == DocumentMode.PREVIEW) {
        IconAction(Lucide.Pencil, "Edit", { viewModel.setMode(DocumentMode.SOURCE) })
    } else {
        IconAction(Lucide.Eye, "Preview", { viewModel.setMode(DocumentMode.PREVIEW) })
    }
    IconAction(Lucide.EllipsisVertical, "Note actions", onMore)
}

@Composable
private fun Content(state: DocumentUiState, viewModel: DocumentViewModel) {
    val preview = state.preview
    when {
        state.isLoading || state.isPreviewLoading -> LoadingState()
        state.error != null -> ErrorState(state.error)
        state.file == null -> EmptyState(Lucide.FileText, "No note open", "Pick one from search or your recent notes.")
        state.mode == DocumentMode.SOURCE -> key(state.file.uri) { SourceEditor(state, viewModel) }
        preview == null -> ErrorState("The preview could not be rendered. Open the source instead.")
        else -> key(state.file.uri) {
            MarkdownPreview(preview, viewModel::openLink, viewModel.scroll, viewModel::onScrollChanged)
        }
    }
}

@Composable
private fun FindBar(find: FindState, viewModel: DocumentViewModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchField(
            find.query,
            "Find in note",
            {
                viewModel.setFindQuery(it)
                it
            },
            { viewModel.setFindQuery("") },
            Modifier.weight(1f).focusRequester(focus),
            onSubmit = viewModel::findNext,
        )
        Text(
            if (find.matches.isEmpty()) "0/0" else "${find.index + 1}/${find.matches.size}",
            Modifier.padding(start = 8.dp),
            LocalPalette.current.muted,
            style = Label,
        )
        val enabled = find.matches.isNotEmpty()
        IconAction(Lucide.ChevronUp, "Previous match", viewModel::findPrevious, size = 40.dp, enabled = enabled)
        IconAction(Lucide.ChevronDown, "Next match", viewModel::findNext, size = 40.dp, enabled = enabled)
        IconAction(Lucide.X, "Close find", viewModel::hideFind, size = 40.dp)
    }
}

@Composable
private fun SourceEditor(state: DocumentUiState, viewModel: DocumentViewModel) {
    val editor = remember { TextFieldState(state.editContent, TextRange(state.cursorOffset)) }
    val focus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<() -> TextLayoutResult?>({ null }) }

    LaunchedEffect(state.editContent) {
        if (!editor.text.contentEquals(state.editContent)) {
            editor.edit {
                replace(0, length, state.editContent)
                placeCursorBeforeCharAt(state.cursorOffset)
            }
        }
    }
    LaunchedEffect(editor) {
        snapshotFlow { editor.text.toString() to editor.selection.start }
            .collect { (text, offset) -> viewModel.onTextChanged(text, offset) }
    }
    LaunchedEffect(state.selectionRequest) {
        val request = state.selectionRequest ?: return@LaunchedEffect
        if (!viewModel.consumeSelectionRequest(request.id)) return@LaunchedEffect
        editor.edit { placeCursorBeforeCharAt(request.offset.coerceIn(0, length)) }
        if (state.find == null) focus.requestFocus() else layout()?.let { scroll.centerOn(it, request.offset) }
    }
    BasicTextField(
        editor,
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp).focusRequester(focus)
            .semantics { contentDescription = "Note source" },
        textStyle = Mono.copy(color = LocalPalette.current.foreground),
        cursorBrush = SolidColor(LocalPalette.current.tint),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        outputTransformation = highlight(state.find),
        onTextLayout = { layout = it },
        scrollState = scroll,
    )
}

private suspend fun ScrollState.centerOn(layout: TextLayoutResult, offset: Int) {
    val line = layout.getLineForOffset(offset.coerceAtMost(layout.layoutInput.text.length))
    animateScrollTo((layout.getLineTop(line) - viewportSize / 2).toInt())
}

@Composable
private fun highlight(find: FindState?): OutputTransformation? {
    val palette = LocalPalette.current
    if (find == null || find.matches.isEmpty()) return null
    return OutputTransformation {
        find.matches.forEachIndexed { index, start ->
            val end = start + find.query.length
            val style = if (index == find.index) {
                SpanStyle(palette.onPrimary, background = palette.primary)
            } else {
                SpanStyle(background = palette.tile)
            }
            if (end <= length) addStyle(style, start, end)
        }
    }
}

@Composable
private fun StatusBar(state: DocumentUiState) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    Arrangement.spacedBy(12.dp),
) {
    val content = state.editContent
    val muted = LocalPalette.current.muted
    val line = MarkdownLines.lineNumberForOffset(content, state.cursorOffset)
    val column = state.cursorOffset - content.lastIndexOf('\n', state.cursorOffset - 1)
    Text("Line $line, column $column", color = muted, style = Label)
    Spacer(Modifier.weight(1f))
    Text(
        facts(count(remember(content) { MarkdownLines.lineCount(content) }, "line"), if (state.isDirty) "unsaved" else "saved"),
        color = muted,
        style = Label,
    )
}
