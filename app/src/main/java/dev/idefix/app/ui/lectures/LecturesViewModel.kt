package dev.idefix.app.ui.lectures

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.LectureEntry
import dev.idefix.app.domain.repository.LectureRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LectureViewer(
    val entry: LectureEntry,
    val content: String? = null,
    val error: String? = null,
)

data class LecturesUiState(
    val lectures: List<LectureEntry> = emptyList(),
    val path: List<LectureEntry> = emptyList(),
    val entries: List<LectureEntry> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val viewer: LectureViewer? = null,
) {
    val currentFolder: LectureEntry? get() = path.lastOrNull()
}

class LecturesViewModel(private val repository: LectureRepository) : ViewModel() {

    private val _state = MutableStateFlow(LecturesUiState())
    val state: StateFlow<LecturesUiState> = _state.asStateFlow()

    private var loading: Job? = null
    private var reading: Job? = null

    init {
        viewModelScope.launch {
            repository.folder.collect { folder ->
                closeViewer()
                _state.value = LecturesUiState()
                if (folder != null) refresh()
            }
        }
    }

    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val lectures = repository.listLectures()
                val folder = _state.value.currentFolder
                val entries = folder?.let { repository.listChildren(it) }.orEmpty()
                _state.update { it.copy(lectures = lectures, entries = entries, isLoading = false) }
            } catch (e: FolderAccessException) {
                _state.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun openLecture(lecture: LectureEntry) = show(listOf(lecture))

    fun openFolder(folder: LectureEntry) = show(_state.value.path + folder)

    fun openBreadcrumb(index: Int) = show(_state.value.path.take(index + 1))

    fun goBack() = show(_state.value.path.dropLast(1))

    fun openText(entry: LectureEntry) {
        reading?.cancel()
        _state.update { it.copy(viewer = LectureViewer(entry)) }
        reading = viewModelScope.launch {
            val viewer = try {
                LectureViewer(entry, content = repository.readText(entry))
            } catch (e: FolderAccessException) {
                LectureViewer(entry, error = e.message)
            }
            _state.update { it.copy(viewer = viewer) }
        }
    }

    fun closeViewer() {
        reading?.cancel()
        _state.update { it.copy(viewer = null) }
    }

    private fun show(path: List<LectureEntry>) {
        closeViewer()
        _state.update { it.copy(path = path, entries = emptyList()) }
        refresh()
    }
}
