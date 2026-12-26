package dev.idefix.app.ui.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.idefix.app.Messages
import dev.idefix.app.domain.model.DocumentMode
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.VaultFile
import dev.idefix.app.domain.repository.IndexRepository
import dev.idefix.app.domain.repository.ReadingPosition
import dev.idefix.app.domain.repository.RecentFilesRepository
import dev.idefix.app.domain.repository.ScrollPosition
import dev.idefix.app.domain.repository.VaultRepository
import dev.idefix.app.util.MarkdownLines
import dev.idefix.app.util.MimeTypes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_FIND_MATCHES = 500
private const val POSITION_SAVE_DELAY_MS = 500L

data class SelectionRequest(val id: Long, val offset: Int)

data class FindState(
    val query: String = "",
    val matches: List<Int> = emptyList(),
    val index: Int = 0,
)

data class DocumentUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val file: VaultFile? = null,
    val fileId: Long? = null,
    val originalContent: String = "",
    val editContent: String = "",
    val mode: DocumentMode = DocumentMode.PREVIEW,
    val isSaving: Boolean = false,
    val cursorOffset: Int = 0,
    val preview: MarkdownDocument? = null,
    val isPreviewLoading: Boolean = false,
    val selectionRequest: SelectionRequest? = null,
    val find: FindState? = null,
    val conflictingContent: String? = null,
    val confirmLeave: Boolean = false,
) {
    val isDirty: Boolean = originalContent != editContent
    val isOpen: Boolean get() = isLoading || error != null || file != null
}

class DocumentViewModel(
    private val vault: VaultRepository,
    private val index: IndexRepository,
    private val recents: RecentFilesRepository,
    private val messages: Messages,
    private val background: CoroutineDispatcher = Dispatchers.Default,
    private val parseDocument: suspend (String) -> MarkdownDocument = { MarkdownDocument.parse(it) },
) : ViewModel() {

    private val _state = MutableStateFlow(DocumentUiState())
    val state: StateFlow<DocumentUiState> = _state.asStateFlow()

    private var openJob: Job? = null
    private var positionJob: Job? = null
    private var previewJob: Job? = null
    private var findJob: Job? = null
    private var afterLeave: (() -> Unit)? = null
    private var selectionId = 0L
    private var consumedSelectionId = 0L

    var scroll = ScrollPosition()
        private set

    fun open(note: NoteRef, line: Int? = null, mode: DocumentMode = DocumentMode.PREVIEW) = leave {
        reset(DocumentUiState(isLoading = true))
        openJob = viewModelScope.launch {
            try {
                load(note, line, mode)
            } catch (e: FolderAccessException) {
                _state.value = DocumentUiState(error = e.message)
            }
        }
    }

    fun openLink(link: String) {
        val current = _state.value.file ?: return
        val target = Uri.decode(link.substringBefore('#'))
        if (target.isBlank()) return
        launch {
            val note = linkCandidates(current.folder, target).firstNotNullOfOrNull { vault.resolve(it) }
                ?: throw FolderAccessException("Linked note not found: $target")
            open(note)
        }
    }

    fun create(path: String) = launch {
        val file = vault.createNote(path.substringBeforeLast('/', ""), path.substringAfterLast('/'))
        index.reindex(file)
        open(file, mode = DocumentMode.SOURCE)
    }

    fun close() = leave { reset(DocumentUiState()) }

    fun saveAndLeave() {
        _state.update { it.copy(confirmLeave = false) }
        save { afterLeave?.invoke() }
    }

    fun discardAndLeave() {
        _state.update { it.copy(editContent = it.originalContent, confirmLeave = false) }
        afterLeave?.invoke()
    }

    fun stay() = _state.update { it.copy(confirmLeave = false) }

    fun consumeSelectionRequest(id: Long): Boolean = (id > consumedSelectionId).also { if (it) consumedSelectionId = id }

    fun setMode(mode: DocumentMode) {
        if (_state.value.mode == mode) return
        _state.update { it.copy(mode = mode) }
        select(_state.value.cursorOffset)
        ensurePreview()
    }

    fun onTextChanged(text: String, cursorOffset: Int) {
        val changed = text != _state.value.editContent
        _state.update { it.copy(editContent = text, cursorOffset = cursorOffset.coerceIn(0, text.length)) }
        if (changed) {
            dropStalePreview()
            ensurePreview()
            _state.value.find?.let { find(it.query, jump = false) }
        }
        schedulePositionSave()
    }

    fun onScrollChanged(position: ScrollPosition) {
        scroll = position
        schedulePositionSave()
    }

    fun save(onSaved: () -> Unit = {}) {
        val current = _state.value
        val file = current.file ?: return
        if (current.isSaving) return
        if (!current.isDirty) return onSaved()
        launchSaving {
            val onDisk = vault.readText(file)
            if (onDisk == current.originalContent) {
                write(file)
                onSaved()
            } else {
                _state.update { it.copy(conflictingContent = onDisk) }
            }
        }
    }

    fun overwriteConflict() {
        val file = _state.value.file ?: return
        _state.update { it.copy(conflictingContent = null) }
        launchSaving { write(file) }
    }

    fun reloadConflict() {
        val content = _state.value.conflictingContent ?: return
        _state.update { it.copy(originalContent = content, editContent = content, conflictingContent = null) }
        select(0)
        dropStalePreview()
        ensurePreview()
    }

    fun dismissConflict() = _state.update { it.copy(conflictingContent = null) }

    fun showFind() {
        setMode(DocumentMode.SOURCE)
        _state.update { it.copy(find = it.find ?: FindState()) }
    }

    fun hideFind() {
        findJob?.cancel()
        _state.update { it.copy(find = null) }
    }

    fun setFindQuery(query: String) = find(query, jump = true)

    fun findNext() = stepFind(1)

    fun findPrevious() = stepFind(-1)

    fun rename(newName: String) {
        val current = _state.value
        val file = current.file ?: return
        if (current.isDirty) return messages.show("Save your changes before renaming")
        launch {
            val renamed = vault.rename(file, newName)
            _state.update { it.copy(file = renamed) }
            current.fileId?.let { index.move(it, renamed) }
        }
    }

    fun delete() {
        val current = _state.value
        val file = current.file ?: return
        launch {
            vault.delete(file)
            reset(DocumentUiState())
            current.fileId?.let { index.remove(it) }
            messages.show("Deleted ${file.filename}")
        }
    }

    private suspend fun load(note: NoteRef, line: Int?, mode: DocumentMode) {
        val file = vault.locate(note) ?: throw FolderAccessException("${note.filename} no longer exists")
        val content = vault.readText(file)
        val preview = if (mode == DocumentMode.PREVIEW) parse(content) else null
        val fileId = index.fileId(file)
        val position = fileId?.let { recents.recordOpen(it) } ?: ReadingPosition()
        scroll = position.scroll
        _state.value = DocumentUiState(
            file = file,
            fileId = fileId,
            originalContent = content,
            editContent = content,
            mode = mode,
            preview = preview,
        )
        select(line?.let { MarkdownLines.offsetForLine(content, it) } ?: position.cursorOffset)
        launch { index.reindex(file) }
    }

    private suspend fun write(file: VaultFile) {
        val content = _state.value.editContent
        vault.writeText(file, content)
        _state.update { it.copy(originalContent = content) }
        index.reindex(file)
    }

    private fun leave(action: () -> Unit) {
        savePosition()
        if (_state.value.isDirty) {
            afterLeave = action
            _state.update { it.copy(confirmLeave = true) }
        } else {
            action()
        }
    }

    private fun reset(state: DocumentUiState) {
        listOf(openJob, positionJob, previewJob, findJob).forEach { it?.cancel() }
        afterLeave = null
        scroll = ScrollPosition()
        _state.value = state
    }

    private fun linkCandidates(folder: String, target: String): List<String> {
        val path = when {
            target.startsWith('/') || folder.isEmpty() -> listOf(target.trimStart('/'))
            else -> listOf(normalize("$folder/$target"), target)
        }
        return path.map(MimeTypes::normalizeMarkdownName)
    }

    private fun normalize(path: String): String = path.split('/').fold(emptyList<String>()) { segments, segment ->
        when (segment) {
            "", "." -> segments
            ".." -> segments.dropLast(1)
            else -> segments + segment
        }
    }.joinToString("/")

    private fun ensurePreview() {
        val current = _state.value
        val content = current.editContent
        if (current.mode != DocumentMode.PREVIEW || current.preview?.content == content) return
        previewJob?.cancel()
        _state.update { it.copy(preview = null, isPreviewLoading = true) }
        previewJob = viewModelScope.launch {
            val parsed = parse(content)
            ensureActive()
            _state.update { it.copy(preview = parsed, isPreviewLoading = false) }
        }
    }

    private fun dropStalePreview() {
        previewJob?.cancel()
        _state.update { it.copy(preview = null, isPreviewLoading = false) }
    }

    private suspend fun parse(content: String): MarkdownDocument? = try {
        parseDocument(content)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun find(query: String, jump: Boolean) {
        findJob?.cancel()
        _state.update { it.copy(find = (it.find ?: FindState()).copy(query = query)) }
        val content = _state.value.editContent
        findJob = viewModelScope.launch {
            val matches = withContext(background) { content.offsetsOf(query) }
            _state.update {
                val index = if (jump) 0 else it.find?.index ?: 0
                it.copy(find = FindState(query, matches, index.coerceIn(0, maxOf(0, matches.lastIndex))))
            }
            if (jump) matches.firstOrNull()?.let(::select)
        }
    }

    private fun stepFind(step: Int) {
        val find = _state.value.find ?: return
        if (find.matches.isEmpty()) return
        val next = (find.index + step).mod(find.matches.size)
        _state.update { it.copy(find = find.copy(index = next)) }
        select(find.matches[next])
    }

    private fun String.offsetsOf(query: String): List<Int> {
        if (query.isBlank()) return emptyList()
        return generateSequence(indexOf(query, ignoreCase = true)) { indexOf(query, it + query.length, ignoreCase = true) }
            .takeWhile { it >= 0 }
            .take(MAX_FIND_MATCHES)
            .toList()
    }

    private fun select(offset: Int) {
        selectionId++
        _state.update {
            val target = offset.coerceIn(0, it.editContent.length)
            it.copy(cursorOffset = target, selectionRequest = SelectionRequest(selectionId, target))
        }
    }

    private fun schedulePositionSave() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            delay(POSITION_SAVE_DELAY_MS)
            savePosition()
        }
    }

    private fun savePosition() {
        val current = _state.value
        val fileId = current.fileId ?: return
        val position = ReadingPosition(current.cursorOffset, scroll)
        launch { recents.updatePosition(fileId, position) }
    }

    private fun launchSaving(block: suspend () -> Unit) {
        _state.update { it.copy(isSaving = true) }
        launch {
            try {
                block()
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { messages.attempt(block) }
    }
}
