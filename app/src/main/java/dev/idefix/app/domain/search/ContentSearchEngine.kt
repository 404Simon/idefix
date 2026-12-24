package dev.idefix.app.domain.search

import dev.idefix.app.domain.model.SNIPPET_HIGHLIGHT_END
import dev.idefix.app.domain.model.SNIPPET_HIGHLIGHT_START
import java.util.regex.PatternSyntaxException

class InvalidSearchException(message: String) : Exception(message)

data class LineHit(val lineNumber: Int, val snippet: String)

class ContentSearchEngine private constructor(private val findIn: (String) -> IntRange?) {

    fun search(content: String, limit: Int = MAX_HITS_PER_FILE): List<LineHit> =
        content.lineSequence()
            .mapIndexedNotNull { index, line -> findIn(line)?.let { LineHit(index + 1, snippetAround(line, it)) } }
            .take(minOf(limit, MAX_HITS_PER_FILE))
            .toList()

    private fun snippetAround(line: String, match: IntRange): String {
        val start = (match.first - SNIPPET_RADIUS).coerceAtLeast(0)
        val end = (match.last + 1 + SNIPPET_RADIUS).coerceAtMost(line.length)
        return buildString {
            if (start > 0) append('…')
            append(line, start, match.first)
            append(SNIPPET_HIGHLIGHT_START)
            append(line, match.first, match.last + 1)
            append(SNIPPET_HIGHLIGHT_END)
            append(line, match.last + 1, end)
            if (end < line.length) append('…')
        }
    }

    companion object {
        private const val MAX_HITS_PER_FILE = 5
        private const val MAX_REGEX_LINE_LENGTH = 20_000
        private const val SNIPPET_RADIUS = 80

        fun literal(query: String, caseSensitive: Boolean) = ContentSearchEngine { line ->
            val index = line.indexOf(query, ignoreCase = !caseSensitive)
            if (index < 0) null else index until index + query.length
        }

        fun regex(pattern: String, caseSensitive: Boolean): ContentSearchEngine {
            val regex = try {
                Regex(pattern, if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            } catch (e: PatternSyntaxException) {
                throw InvalidSearchException("Invalid regex: ${e.description}")
            }
            return ContentSearchEngine { line -> regex.find(line.take(MAX_REGEX_LINE_LENGTH))?.range }
        }
    }
}
