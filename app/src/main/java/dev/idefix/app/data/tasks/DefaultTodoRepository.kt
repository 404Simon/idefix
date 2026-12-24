package dev.idefix.app.data.tasks

import dev.idefix.app.data.database.FtsDao
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.TodoConflictException
import dev.idefix.app.domain.model.TodoDraft
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.domain.model.TodoList
import dev.idefix.app.domain.repository.IndexRepository
import dev.idefix.app.domain.repository.SearchRepository
import dev.idefix.app.domain.repository.TodoRepository
import dev.idefix.app.domain.repository.VaultRepository
import dev.idefix.app.domain.tasks.TodoEditor
import dev.idefix.app.domain.tasks.TodoParser
import java.time.LocalDateTime

class DefaultTodoRepository(
    private val search: SearchRepository,
    private val ftsDao: FtsDao,
    private val vault: VaultRepository,
    private val index: IndexRepository,
) : TodoRepository {

    override suspend fun loadLists(): List<TodoList> {
        val now = LocalDateTime.now()
        return search.notes()
            .filter { TodoList.isTodoFile(it.filename) }
            .map { note ->
                val tasks = tasksOf(note.fileId)
                TodoList(
                    fileId = note.fileId,
                    uri = note.uri,
                    relativePath = note.relativePath,
                    openCount = tasks.count { !it.completed },
                    overdueCount = tasks.count { it.isOverdue(now) },
                )
            }
            .sortedWith(TodoList.displayOrder)
    }

    override suspend fun loadTasks(list: TodoList): List<TodoItem> = tasksOf(list.fileId)

    override suspend fun addTask(list: TodoList, draft: TodoDraft) =
        edit(list) { TodoEditor.appendTask(it, draft) }

    override suspend fun updateTask(list: TodoList, task: TodoItem, draft: TodoDraft) =
        edit(list) { TodoEditor.updateTask(it, task, draft) }

    override suspend fun setCompleted(list: TodoList, task: TodoItem, completed: Boolean) =
        edit(list) { TodoEditor.setCompleted(it, task, completed) }

    override suspend fun deleteTask(list: TodoList, task: TodoItem) =
        edit(list) { TodoEditor.deleteTask(it, task) }

    override suspend fun createList(name: String): TodoList {
        val filename = TodoList.fileNameFor(name)
        if (vault.resolve(filename) != null) {
            throw TodoConflictException("A list named ${TodoList.displayName(filename)} already exists")
        }
        val file = vault.createNote(folder = "", filename)
        return TodoList(index.reindex(file), file.uri, file.relativePath)
    }

    private suspend fun tasksOf(fileId: Long): List<TodoItem> =
        TodoParser.parse(ftsDao.contentFor(fileId).orEmpty())

    private suspend fun edit(list: TodoList, transform: (String) -> String) {
        val file = vault.locate(list) ?: throw FolderAccessException("${list.filename} no longer exists")
        vault.writeText(file, transform(vault.readText(file)))
        index.reindex(file)
    }
}
