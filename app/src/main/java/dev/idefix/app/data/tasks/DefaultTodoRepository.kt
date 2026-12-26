package dev.idefix.app.data.tasks

import dev.idefix.app.data.database.FtsDao
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.TodoConflictException
import dev.idefix.app.domain.model.TodoDraft
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.domain.model.TodoList
import dev.idefix.app.domain.model.VaultFile
import dev.idefix.app.domain.repository.IndexRepository
import dev.idefix.app.domain.repository.SearchRepository
import dev.idefix.app.domain.repository.TodoRepository
import dev.idefix.app.domain.repository.VaultRepository
import dev.idefix.app.domain.tasks.TodoEditor
import dev.idefix.app.domain.tasks.TodoParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DefaultTodoRepository(
    private val search: SearchRepository,
    private val ftsDao: FtsDao,
    private val vault: VaultRepository,
    private val index: IndexRepository,
) : TodoRepository {

    override suspend fun loadLists(): List<TodoList> = withContext(Dispatchers.Default) {
        search.notes()
            .filter { TodoList.isTodoFile(it.filename) }
            .map { TodoList(it.fileId, it.uri, it.relativePath, TodoParser.parse(ftsDao.contentFor(it.fileId).orEmpty())) }
            .sortedWith(TodoList.displayOrder)
    }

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

    override suspend fun deleteList(list: TodoList) {
        vault.delete(locate(list))
        index.remove(list.fileId)
    }

    private suspend fun locate(list: TodoList): VaultFile =
        vault.locate(list) ?: throw FolderAccessException("${list.filename} no longer exists")

    private suspend fun edit(list: TodoList, transform: (String) -> String) {
        val file = locate(list)
        vault.writeText(file, transform(vault.readText(file)))
        index.reindex(file)
    }
}
