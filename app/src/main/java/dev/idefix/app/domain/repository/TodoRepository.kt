package dev.idefix.app.domain.repository

import dev.idefix.app.domain.model.TodoDraft
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.domain.model.TodoList

interface TodoRepository {
    suspend fun loadLists(): List<TodoList>

    suspend fun loadTasks(list: TodoList): List<TodoItem>

    suspend fun addTask(list: TodoList, draft: TodoDraft)

    suspend fun updateTask(list: TodoList, task: TodoItem, draft: TodoDraft)

    suspend fun setCompleted(list: TodoList, task: TodoItem, completed: Boolean)

    suspend fun deleteTask(list: TodoList, task: TodoItem)

    suspend fun createList(name: String): TodoList
}
