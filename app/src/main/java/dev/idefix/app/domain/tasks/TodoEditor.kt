package dev.idefix.app.domain.tasks

import dev.idefix.app.domain.model.TodoConflictException
import dev.idefix.app.domain.model.TodoDraft
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.util.MarkdownLines

object TodoEditor {

    fun appendTask(content: String, draft: TodoDraft): String {
        val newline = MarkdownLines.detectNewline(content)
        val block = renderBlock(draft, completed = false).joinToString(newline)
        val existing = content.trimEnd()
        if (existing.isEmpty()) {
            return block + newline
        }
        val lastTask = TodoParser.parse(content).lastOrNull()
        val lastLine = MarkdownLines.split(existing).size
        val separator = if (lastTask?.endLine == lastLine) newline else newline + newline
        val updated = existing + separator + block + newline
        return normaliseSpacing(updated)
    }

    fun updateTask(
        content: String,
        task: TodoItem,
        draft: TodoDraft,
    ): String {
        val target = locateTask(content, task)
        if (target.body != task.body || target.due != task.due) {
            throw changedElsewhere()
        }
        return rewriteLocated(content, target, draft, target.completed)
    }

    fun setCompleted(
        content: String,
        task: TodoItem,
        completed: Boolean,
    ): String {
        val target = locateTask(content, task)
        return rewriteLocated(
            content = content,
            target = target,
            draft = TodoDraft(target.title, target.body, target.due),
            completed = completed,
        )
    }

    fun deleteTask(content: String, task: TodoItem): String {
        val target = locateTask(content, task)
        val ranges = MarkdownLines.split(content)
        val start = ranges[target.startLine - 1].start
        val end = ranges[target.endLine - 1].end
        val newline = MarkdownLines.detectNewline(content)
        var removeEnd = end
        if (content.startsWith(newline, removeEnd)) {
            removeEnd += newline.length
        }
        return normaliseSpacing(content.removeRange(start, removeEnd))
    }

    private fun rewriteLocated(
        content: String,
        target: TodoItem,
        draft: TodoDraft,
        completed: Boolean,
    ): String {
        val ranges = MarkdownLines.split(content)
        val start = ranges[target.startLine - 1].start
        val end = ranges[target.endLine - 1].end
        val newline = MarkdownLines.detectNewline(content)
        val trailingNewline = end < content.length || content.endsWith("\n")
        val block = renderBlock(draft, completed).joinToString(newline) +
            if (trailingNewline) newline else ""
        return normaliseSpacing(content.substring(0, start) + block + content.substring(end))
    }

    private fun locateTask(content: String, task: TodoItem): TodoItem {
        val candidates = TodoParser.parse(content).filter { it.title == task.title && it.completed == task.completed }
        return candidates.firstOrNull { it.startLine == task.startLine }
            ?: candidates.singleOrNull()
            ?: throw changedElsewhere()
    }

    private fun changedElsewhere() = TodoConflictException("The task was changed in another app")

    private fun normaliseSpacing(content: String): String {
        val blocks = TodoParser.parse(content)
        if (blocks.isEmpty()) return content
        val newline = MarkdownLines.detectNewline(content)
        val lines = MarkdownLines.split(content).map { it.text }
        val output = ArrayList<String>(lines.size)
        var cursor = 0

        blocks.forEach { block ->
            val start = block.startLine - 1
            val end = block.endLine - 1
            val gap = lines.subList(cursor, start)
            if (gap.any { it.isNotBlank() }) {
                output += gap
            }
            output += lines.subList(start, end + 1)
            cursor = end + 1
        }

        val trailing = lines.subList(cursor, lines.size)
        if (trailing.any { it.isNotBlank() }) {
            output += trailing
        }

        val joined = output.joinToString(newline)
        return if (content.endsWith("\n")) joined + newline else joined
    }

    private fun renderBlock(draft: TodoDraft, completed: Boolean): List<String> {
        val lines = ArrayList<String>()
        lines += "- [${if (completed) "x" else " "}] ${draft.title.trim()}"
        draft.due?.let { lines += "  due: ${TodoParser.formatDue(it)}" }
        draft.body.replace("\r\n", "\n").trim('\n').lineSequence().forEach { line ->
            lines += if (line.isBlank()) "" else "  $line"
        }
        return lines
    }
}
