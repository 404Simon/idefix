package dev.idefix.app.domain.model

import java.time.LocalDateTime

data class TodoList(
    val fileId: Long,
    override val uri: String,
    override val relativePath: String,
    val tasks: List<TodoItem> = emptyList(),
) : NoteRef {
    val openCount: Int get() = tasks.count { !it.completed }
    val overdueCount: Int get() = LocalDateTime.now().let { now -> tasks.count { it.isOverdue(now) } }
    val name: String get() = displayName(filename)
    val isMain: Boolean get() = filename.equals(MAIN_FILE, ignoreCase = true)

    companion object {
        private const val MAIN_FILE = "TODO.md"
        private const val SUFFIX = ".TODO.md"

        val displayOrder: Comparator<TodoList> = compareBy(
            { !it.isMain },
            { it.filename.lowercase() },
            { it.relativePath.lowercase() },
        )

        fun isTodoFile(filename: String): Boolean =
            filename.equals(MAIN_FILE, ignoreCase = true) ||
                filename.endsWith(SUFFIX, ignoreCase = true)

        fun displayName(filename: String): String {
            if (filename.equals(MAIN_FILE, ignoreCase = true)) return "Main"
            return filename.dropLast(SUFFIX.length)
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                .ifBlank { "Main" }
        }

        fun fileNameFor(name: String): String {
            val cleaned = name.trim()
                .replace('/', '-')
                .replace('\\', '-')
                .replace(Regex("""\s+"""), " ")
                .trimStart('.')
                .trim()
            val base = cleaned
                .removeSuffix(".md")
                .removeSuffix(".MD")
                .removeSuffix(".TODO")
                .removeSuffix(".todo")
                .trim()
            return when {
                base.isBlank() ||
                    base.equals("main", ignoreCase = true) ||
                    base.equals("todo", ignoreCase = true) -> MAIN_FILE

                isTodoFile(cleaned) -> cleaned
                else -> "$base$SUFFIX"
            }
        }
    }
}

data class TodoItem(
    val startLine: Int,
    val endLine: Int,
    val title: String,
    val body: String,
    val completed: Boolean,
    val due: LocalDateTime?,
) {
    fun isOverdue(now: LocalDateTime = LocalDateTime.now()): Boolean =
        !completed && due != null && due.isBefore(now)

    fun isInTheFuture(now: LocalDateTime = LocalDateTime.now()): Boolean =
        due != null && due.isAfter(now)
}

data class TodoDraft(
    val title: String,
    val body: String = "",
    val due: LocalDateTime? = null,
)

class TodoConflictException(message: String) : Exception(message)
