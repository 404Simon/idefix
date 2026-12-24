package dev.idefix.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.idefix.app.domain.model.RecentFile
import dev.idefix.app.domain.model.MODUL_PREFIX
import dev.idefix.app.domain.model.SearchCommand
import dev.idefix.app.domain.model.SearchMode
import dev.idefix.app.domain.model.SearchResult
import dev.idefix.app.domain.repository.RecentFilesRepository
import dev.idefix.app.domain.repository.SearchRepository
import dev.idefix.app.domain.repository.SettingsRepository
import dev.idefix.app.util.NoteSlug
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val FILENAME_DEBOUNCE_MS = 60L
private const val CONTENT_DEBOUNCE_MS = 160L

data class SearchUiState(
    val query: String = "",
    val mode: SearchMode = SearchMode.FILENAME,
    val caseSensitive: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val error: String? = null,
    val searchedQuery: String = "",
    val selectedIndex: Int = 0,
    val recentFiles: List<RecentFile> = emptyList(),
    val durationMs: Long = 0,
    val commandArmed: Boolean = true,
    val creatingNote: Boolean = false,
    val prefixOnly: Boolean = false,
    val commandRevision: Int = 0,
) {
    val isPristine: Boolean
        get() = query.isEmpty() && commandArmed && !creatingNote

    val selectedResult: SearchResult?
        get() = results.getOrNull(selectedIndex)

    val newNoteName: String
        get() = NoteSlug.slugify(query)

    val placeholder: String
        get() = when {
            creatingNote -> "Title for new note…"
            mode == SearchMode.TEXT -> "Grep note contents…"
            mode == SearchMode.FILENAME -> "Search file names…"
            mode == SearchMode.LITERAL -> "Exact text…"
            else -> "Regular expression…"
        }

    val activeCommand: SearchCommand?
        get() = when {
            creatingNote -> SearchCommand.NEW_NOTE
            prefixOnly -> SearchCommand.MODUL
            mode == SearchMode.FILENAME -> SearchCommand.FILENAME
            mode == SearchMode.TEXT -> SearchCommand.GREP
            else -> null
        }
}

class SearchViewModel(
    private val searchRepository: SearchRepository,
    private val recentFilesRepository: RecentFilesRepository,
    private val settingsRepository: SettingsRepository,
    indexRevision: Flow<Long>,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            val stored = settingsRepository.settings.first()
            _state.update { if (it.isPristine) it.copy(mode = stored.lastSearchMode) else it }
            settingsRepository.settings.collect { settings ->
                if (settings.caseSensitiveSearch != _state.value.caseSensitive) {
                    _state.update { it.copy(caseSensitive = settings.caseSensitiveSearch) }
                    scheduleSearch(immediate = true)
                }
            }
        }
        viewModelScope.launch {
            recentFilesRepository.recentFiles.collect { files -> _state.update { it.copy(recentFiles = files) } }
        }
        viewModelScope.launch {
            indexRevision.drop(1).collect { scheduleSearch(immediate = true, keepSelection = true) }
        }
    }

    fun setQuery(query: String): String {
        val current = _state.value
        val command = query.singleOrNull()
            ?.takeIf { current.commandArmed && !current.creatingNote && current.query.isEmpty() }
            ?.let(SearchCommand::fromKey)
            ?.takeIf { it != current.activeCommand }
        when {
            command != null -> run(command)
            query.isEmpty() -> clear()
            else -> {
                _state.update { it.copy(query = query, selectedIndex = 0, commandArmed = false) }
                scheduleSearch()
            }
        }
        return _state.value.query
    }

    fun applyCommand(command: SearchCommand) {
        run(command)
        _state.update { it.copy(commandRevision = it.commandRevision + 1) }
    }

    fun resetFilter() {
        clear()
        _state.update { it.copy(commandRevision = it.commandRevision + 1) }
    }

    fun rearmCommand() {
        _state.update {
            if (it.query.isBlank() && !it.creatingNote) it.copy(commandArmed = true) else it
        }
    }

    fun setMode(mode: SearchMode) {
        val current = _state.value
        if (current.mode == mode && !current.prefixOnly && !current.creatingNote) return
        switchMode(mode)
        scheduleSearch(immediate = true)
    }

    private fun run(command: SearchCommand) {
        when (command) {
            SearchCommand.FILENAME -> switchMode(SearchMode.FILENAME)
            SearchCommand.GREP -> switchMode(SearchMode.TEXT)
            SearchCommand.MODUL -> {
                switchMode(SearchMode.FILENAME)
                _state.update { it.copy(query = MODUL_PREFIX, selectedIndex = 0, prefixOnly = true) }
                scheduleSearch(immediate = true)
            }

            SearchCommand.NEW_NOTE -> {
                searchJob?.cancel()
                _state.update { it.cleared().copy(creatingNote = true, commandArmed = false) }
            }
        }
    }

    private fun clear() {
        searchJob?.cancel()
        _state.update { it.cleared() }
        rememberMode(SearchMode.FILENAME)
    }

    private fun switchMode(mode: SearchMode) {
        _state.update {
            it.copy(
                mode = mode,
                creatingNote = false,
                commandArmed = false,
                prefixOnly = false,
            )
        }
        rememberMode(mode)
    }

    fun selectIndex(index: Int) {
        val size = _state.value.results.size
        if (size == 0) return
        _state.update { it.copy(selectedIndex = index.coerceIn(0, size - 1)) }
    }

    fun moveSelection(delta: Int) {
        selectIndex(_state.value.selectedIndex + delta)
    }

    fun submit() {
        if (!_state.value.creatingNote) scheduleSearch(immediate = true)
    }

    private fun SearchUiState.cleared() = SearchUiState(
        caseSensitive = caseSensitive,
        recentFiles = recentFiles,
        commandRevision = commandRevision,
    )

    private fun rememberMode(mode: SearchMode) {
        viewModelScope.launch { settingsRepository.update { it.copy(lastSearchMode = mode) } }
    }

    private fun scheduleSearch(immediate: Boolean = false, keepSelection: Boolean = false) {
        searchJob?.cancel()
        val requested = _state.value
        val query = requested.query.trim()
        if (query.isEmpty() || requested.creatingNote) return
        searchJob = viewModelScope.launch {
            if (!immediate) delay(if (requested.mode == SearchMode.FILENAME) FILENAME_DEBOUNCE_MS else CONTENT_DEBOUNCE_MS)
            _state.update { it.copy(isSearching = true) }
            val outcome = searchRepository.search(query, requested.mode, requested.caseSensitive, requested.prefixOnly)
            _state.update {
                it.copy(
                    results = outcome.results,
                    isSearching = false,
                    error = outcome.error,
                    searchedQuery = query,
                    selectedIndex = if (keepSelection) it.selectedIndex.coerceIn(0, maxOf(0, outcome.results.lastIndex)) else 0,
                    durationMs = outcome.durationMs,
                )
            }
        }
    }
}
