package dev.idefix.app.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.idefix.app.Messages
import dev.idefix.app.domain.model.TodoDraft
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.domain.model.TodoList
import dev.idefix.app.domain.repository.TodoRepository
import dev.idefix.app.sync.SyncCoordinator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime

data class TasksUiState(
    val lists: List<TodoList> = emptyList(),
    val selectedPath: String? = null,
    val hideFuture: Boolean = false,
    val isLoading: Boolean = true,
    val pendingLines: Set<Int> = emptySet(),
    val creatingListPath: String? = null,
) {
    val selectedList: TodoList? get() = lists.firstOrNull { it.relativePath == selectedPath }
    val tasks: List<TodoItem> get() = selectedList?.tasks.orEmpty()

    fun visible(tasks: List<TodoItem>, now: LocalDateTime = LocalDateTime.now()): List<TodoItem> =
        if (hideFuture) tasks.filterNot { it.isInTheFuture(now) } else tasks

    fun canEdit(task: TodoItem): Boolean = task.startLine > 0 && task.startLine !in pendingLines
}

class TasksViewModel(
    private val todos: TodoRepository,
    private val sync: SyncCoordinator,
    private val messages: Messages,
    indexRevision: Flow<Long>,
) : ViewModel() {

    private val _state = MutableStateFlow(TasksUiState())
    val state: StateFlow<TasksUiState> = _state.asStateFlow()

    private val writeLock = Mutex()
    private var loading: Job? = null
    private var nextTemporaryLine = -1

    init {
        viewModelScope.launch { indexRevision.collect { refresh() } }
    }

    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch { messages.attempt { load() } }
    }

    fun selectList(list: TodoList) = select(list.relativePath)

    fun closeList() = select(null)

    fun setHideFuture(enabled: Boolean) = _state.update { it.copy(hideFuture = enabled) }

    fun toggle(task: TodoItem) {
        val changed = task.copy(completed = !task.completed)
        change(task, changed) { todos.setCompleted(it, task, changed.completed) }
    }

    fun saveTask(existing: TodoItem?, draft: TodoDraft) {
        if (existing == null) return addTask(draft)
        val changed = existing.copy(title = draft.title, body = draft.body, due = draft.due)
        change(existing, changed) { todos.updateTask(it, existing, draft) }
    }

    fun deleteTask(task: TodoItem) = change(task, null) { todos.deleteTask(it, task) }

    fun createList(name: String) {
        val path = TodoList.fileNameFor(name)
        if (_state.value.lists.any { it.relativePath.equals(path, ignoreCase = true) }) {
            messages.show("${TodoList.displayName(path)} already exists")
            return
        }
        _state.update { it.copy(creatingListPath = path).withCreatingList() }
        write {
            try {
                val created = todos.createList(name)
                _state.update { it.without(path).withList(created).copy(selectedPath = it.selectedPath ?: path) }
            } finally {
                _state.update { it.copy(creatingListPath = null) }
            }
        }
    }

    fun deleteList(list: TodoList) {
        closeList()
        _state.update { it.without(list.relativePath) }
        write { todos.deleteList(list) }
    }

    private fun select(path: String?) = _state.update {
        if (it.selectedPath == path) it else it.copy(selectedPath = path, pendingLines = emptySet())
    }

    private fun addTask(draft: TodoDraft) {
        val list = _state.value.selectedList ?: return
        val line = nextTemporaryLine--
        val added = TodoItem(line, line, draft.title, draft.body, completed = false, due = draft.due)
        _state.update { it.withTasks(it.tasks + added, it.pendingLines + line) }
        write(line) { todos.addTask(list, draft) }
    }

    private fun change(task: TodoItem, changed: TodoItem?, save: suspend (TodoList) -> Unit) {
        val state = _state.value
        val list = state.selectedList ?: return
        if (!state.canEdit(task)) return
        val line = task.startLine
        _state.update { current ->
            current.withTasks(
                current.tasks.mapNotNull { if (it.startLine == line) changed else it },
                current.pendingLines + line,
            )
        }
        write(line) { save(list) }
    }

    private fun write(line: Int? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            sync.track {
                writeLock.withLock {
                    messages.attempt(block)
                    _state.update { state -> state.copy(pendingLines = state.pendingLines.filterTo(HashSet()) { it != line }) }
                    messages.attempt { load() }
                }
            }
        }
    }

    private suspend fun load() {
        val lists = todos.loadLists()
        _state.update { state ->
            state.copy(lists = lists, isLoading = false).run { withTasks(state.keepPending(tasks)) }.withCreatingList()
        }
    }

    private fun TasksUiState.keepPending(loaded: List<TodoItem>): List<TodoItem> {
        val pending = tasks.filter { it.startLine in pendingLines }.associateBy { it.startLine }
        return loaded.mapNotNull { if (it.startLine in pendingLines) pending[it.startLine] else it } +
            pending.values.filter { it.startLine < 0 }
    }

    private fun TasksUiState.withCreatingList(): TasksUiState {
        val path = creatingListPath ?: return this
        if (lists.any { it.relativePath == path }) return this
        return withList(TodoList(0, "", path))
    }

    private fun TasksUiState.withList(list: TodoList) = copy(lists = (lists + list).sortedWith(TodoList.displayOrder))

    private fun TasksUiState.without(path: String) = copy(lists = lists.filterNot { it.relativePath == path })

    private fun TasksUiState.withTasks(tasks: List<TodoItem>, pendingLines: Set<Int> = this.pendingLines) = copy(
        pendingLines = pendingLines,
        lists = lists.map { if (it.relativePath == selectedPath) it.copy(tasks = tasks) else it },
    )
}
