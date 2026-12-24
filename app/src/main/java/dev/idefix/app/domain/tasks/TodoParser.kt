package dev.idefix.app.domain.tasks

import dev.idefix.app.domain.model.TodoItem
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

object TodoParser {

    private val taskLine = Regex("""^[-*+][ \t]+\[([ xX])][ \t]+(.*)$""")
    private val dueLine = Regex("""(?i)^due:\s*(.+)$""")
    private val dueFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val dueFormatterIso = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    private val dateOnlyFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun formatDue(value: LocalDateTime): String = value.format(dueFormatter)

    fun parseDue(value: String): LocalDateTime? {
        val trimmed = value.trim()
        return sequenceOf(
            { LocalDateTime.parse(trimmed, dueFormatter) },
            { LocalDateTime.parse(trimmed, dueFormatterIso) },
            { LocalDate.parse(trimmed, dateOnlyFormatter).atTime(LocalTime.of(23, 59)) },
        ).mapNotNull { candidate ->
            try {
                candidate()
            } catch (_: DateTimeParseException) {
                null
            }
        }.firstOrNull()
    }

    fun parse(content: String): List<TodoItem> {
        val tasks = ArrayList<TodoItem>()
        var builder: Builder? = null
        var lastContentLine = 0
        var pendingBlankLines = 0
        var lineNumber = 0
        var fence: String? = null

        for (line in content.lineSequence()) {
            lineNumber++
            val topLevelFence = line == line.trimStart() &&
                (line.startsWith("```") || line.startsWith("~~~"))
            if (topLevelFence) {
                val marker = line.take(3)
                if (fence == null) {
                    builder?.let { tasks.add(it.finish(lastContentLine)) }
                    builder = null
                    pendingBlankLines = 0
                    fence = marker
                } else if (marker == fence) {
                    fence = null
                }
                continue
            }
            if (fence != null) continue

            val header = taskLine.matchEntire(line)
            if (header != null) {
                builder?.let { tasks.add(it.finish(lastContentLine)) }
                builder = Builder(
                    startLine = lineNumber,
                    completed = header.groupValues[1].equals("x", ignoreCase = true),
                    title = header.groupValues[2].trim(),
                )
                lastContentLine = lineNumber
                pendingBlankLines = 0
                continue
            }

            val current = builder ?: continue
            if (line.isBlank()) {
                pendingBlankLines++
                continue
            }
            if (line.first().isWhitespace()) {
                val stripped = stripIndent(line)
                val dueMatch = dueLine.matchEntire(stripped)
                if (current.body.isEmpty() && current.due == null && dueMatch != null) {
                    val parsedDue = parseDue(dueMatch.groupValues[1])
                    if (parsedDue != null) {
                        current.due = parsedDue
                        lastContentLine = lineNumber
                        pendingBlankLines = 0
                        continue
                    }
                }
                repeat(pendingBlankLines) { current.body.add("") }
                pendingBlankLines = 0
                current.body.add(stripped)
                lastContentLine = lineNumber
            } else {
                tasks.add(current.finish(lastContentLine))
                builder = null
                pendingBlankLines = 0
            }
        }
        builder?.let { tasks.add(it.finish(lastContentLine)) }
        return tasks
    }

    private fun stripIndent(line: String): String = when {
        line.startsWith("\t") -> line.substring(1)
        line.startsWith("  ") -> line.substring(2)
        else -> line.trimStart()
    }

    private class Builder(
        val startLine: Int,
        val completed: Boolean,
        val title: String,
        var due: LocalDateTime? = null,
        val body: MutableList<String> = ArrayList(),
    ) {
        fun finish(endLine: Int) = TodoItem(
            startLine = startLine,
            endLine = endLine.coerceAtLeast(startLine),
            title = title,
            body = body.joinToString("\n").trimEnd(),
            completed = completed,
            due = due,
        )
    }
}
