package dev.idefix.app.ui.tasks

import dev.idefix.app.Messages
import dev.idefix.app.domain.model.TodoDraft
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.domain.model.TodoList
import dev.idefix.app.domain.repository.TodoRepository
import dev.idefix.app.sync.SyncCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun addingATodoShowsTheRowBeforeTheWriteFinishes() = runTest(dispatcher.scheduler) {
        val viewModel = TasksViewModel(FakeTodoRepository(), SyncCoordinator(), Messages(), MutableStateFlow(0L))
        advanceUntilIdle()
        viewModel.selectList(viewModel.state.value.lists.first())
        advanceUntilIdle()

        viewModel.saveTask(null, TodoDraft("New todo"))

        val optimistic = viewModel.state.value.tasks.first { it.title == "New todo" }
        assertTrue(optimistic.startLine < 0)
        assertTrue(optimistic.startLine in viewModel.state.value.pendingLines)

        advanceUntilIdle()

        val persisted = viewModel.state.value.tasks.first { it.title == "New todo" }
        assertTrue(persisted.startLine > 0)
        assertTrue(viewModel.state.value.tasks.none { it.startLine < 0 })
    }

    @Test
    fun aFailedWriteClearsThePendingOptimisticState() =
        runTest(dispatcher.scheduler) {
            val viewModel = TasksViewModel(FakeTodoRepository(failWrites = true), SyncCoordinator(), Messages(), MutableStateFlow(0L))
            advanceUntilIdle()
            viewModel.selectList(viewModel.state.value.lists.first())
            advanceUntilIdle()

            viewModel.saveTask(null, TodoDraft("Broken todo"))
            assertTrue(viewModel.state.value.tasks.any { it.startLine < 0 })

            advanceUntilIdle()

            assertTrue(viewModel.state.value.pendingLines.isEmpty())
            assertTrue(viewModel.state.value.tasks.isEmpty())
        }

    @Test
    fun aRefreshDuringWritesKeepsOtherOptimisticRows() = runTest(dispatcher.scheduler) {
        val repository = FakeTodoRepository()
        repository.seedTasks(2)
        val viewModel = TasksViewModel(repository, SyncCoordinator(), Messages(), MutableStateFlow(0L))
        advanceUntilIdle()
        viewModel.selectList(viewModel.state.value.lists.first())
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        repository.gate = gate
        val first = viewModel.state.value.tasks.first { it.startLine == 1 }
        val second = viewModel.state.value.tasks.first { it.startLine == 2 }
        viewModel.toggle(first)
        viewModel.toggle(second)
        assertTrue(viewModel.state.value.tasks.all { it.completed })

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.tasks.all { it.completed })
        assertTrue(viewModel.state.value.pendingLines.containsAll(listOf(1, 2)))

        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.tasks.all { it.completed })
        assertTrue(viewModel.state.value.pendingLines.isEmpty())
    }

    @Test
    fun creatingAListShowsItBeforeTheFileExists() = runTest(dispatcher.scheduler) {
        val viewModel = TasksViewModel(FakeTodoRepository(), SyncCoordinator(), Messages(), MutableStateFlow(0L))
        advanceUntilIdle()

        viewModel.createList("job")

        val provisional = viewModel.state.value.lists.first { it.relativePath == "job.TODO.md" }
        assertEquals("Job", provisional.name)
        assertEquals("job.TODO.md", viewModel.state.value.creatingListPath)

        advanceUntilIdle()

        assertNull(viewModel.state.value.creatingListPath)
        assertEquals("job.TODO.md", viewModel.state.value.selectedList?.relativePath)
    }

    @Test
    fun openingAListShowsItsTodosImmediately() = runTest(dispatcher.scheduler) {
        val viewModel = TasksViewModel(FakeTodoRepository().apply { seedTasks(2) }, SyncCoordinator(), Messages(), MutableStateFlow(0L))
        advanceUntilIdle()

        viewModel.selectList(viewModel.state.value.lists.first())

        assertEquals(2, viewModel.state.value.tasks.size)
    }

    @Test
    fun deletingAListClosesAndHidesItBeforeTheFileIsGone() = runTest(dispatcher.scheduler) {
        val repository = FakeTodoRepository().apply { gate = CompletableDeferred() }
        val viewModel = TasksViewModel(repository, SyncCoordinator(), Messages(), MutableStateFlow(0L))
        advanceUntilIdle()
        val list = viewModel.state.value.lists.first()
        viewModel.selectList(list)

        viewModel.deleteList(list)

        assertNull(viewModel.state.value.selectedList)
        assertTrue(viewModel.state.value.lists.isEmpty())
        repository.gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.lists.isEmpty())
    }

    @Test
    fun aListThatCannotBeDeletedComesBack() = runTest(dispatcher.scheduler) {
        val viewModel = TasksViewModel(FakeTodoRepository(failWrites = true), SyncCoordinator(), Messages(), MutableStateFlow(0L))
        advanceUntilIdle()

        viewModel.deleteList(viewModel.state.value.lists.first())
        advanceUntilIdle()

        assertEquals(listOf("TODO.md"), viewModel.state.value.lists.map { it.relativePath })
    }

    private class FakeTodoRepository(
        private val failWrites: Boolean = false,
    ) : TodoRepository {
        private var lists = listOf(
            TodoList(
                fileId = 1,
                uri = "content://1",
                relativePath = "TODO.md",
            ),
        )
        private val tasks = mutableMapOf<String, MutableList<TodoItem>>()
        var gate: CompletableDeferred<Unit>? = null

        fun seedTasks(count: Int) {
            tasks["TODO.md"] = (1..count)
                .map { todo(it, "Task $it") }
                .toMutableList()
        }

        override suspend fun loadLists(): List<TodoList> =
            lists.map { it.copy(tasks = tasks[it.relativePath].orEmpty().toList()) }

        override suspend fun addTask(list: TodoList, draft: TodoDraft) {
            if (failWrites) error("write failed")
            val current = tasks.getOrPut(list.relativePath) { mutableListOf() }
            val line = current.size + 1
            current += todo(line, draft.title)
        }

        override suspend fun updateTask(
            list: TodoList,
            task: TodoItem,
            draft: TodoDraft,
        ) {
            val current = tasks.getOrPut(list.relativePath) { mutableListOf() }
            current.replaceAll {
                if (it.startLine == task.startLine) {
                    it.copy(title = draft.title, body = draft.body, due = draft.due)
                } else {
                    it
                }
            }
        }

        override suspend fun setCompleted(
            list: TodoList,
            task: TodoItem,
            completed: Boolean,
        ) {
            gate?.await()
            val current = tasks.getOrPut(list.relativePath) { mutableListOf() }
            current.replaceAll {
                if (it.startLine == task.startLine) it.copy(completed = completed) else it
            }
        }

        override suspend fun deleteTask(
            list: TodoList,
            task: TodoItem,
        ) {
            tasks[list.relativePath]?.removeAll { it.startLine == task.startLine }
        }

        override suspend fun createList(name: String): TodoList {
            val created = TodoList(lists.size + 1L, "content://${lists.size + 1}", TodoList.fileNameFor(name))
            lists = lists + created
            return created
        }

        override suspend fun deleteList(list: TodoList) {
            gate?.await()
            if (failWrites) error("write failed")
            lists = lists.filterNot { it.relativePath == list.relativePath }
        }

        private fun todo(line: Int, title: String) = TodoItem(
            startLine = line,
            endLine = line,
            title = title,
            body = "",
            completed = false,
            due = null,
        )
    }
}
