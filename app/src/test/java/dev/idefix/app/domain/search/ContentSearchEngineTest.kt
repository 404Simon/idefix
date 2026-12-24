package dev.idefix.app.domain.search

import dev.idefix.app.domain.model.SNIPPET_HIGHLIGHT_END
import dev.idefix.app.domain.model.SNIPPET_HIGHLIGHT_START
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentSearchEngineTest {

    @Test
    fun literalSearchFindsAllLines() {
        val hits = ContentSearchEngine.literal("alpha", caseSensitive = false)
            .search("alpha beta\ngamma\nALPHA again\ndelta alpha")
        assertEquals(listOf(1, 3, 4), hits.map { it.lineNumber })
        assertEquals("${SNIPPET_HIGHLIGHT_START}alpha$SNIPPET_HIGHLIGHT_END beta", hits.first().snippet)
    }

    @Test
    fun literalSearchRespectsCaseSensitivity() {
        val content = "Alpha\nalpha"
        assertEquals(2, ContentSearchEngine.literal("alpha", caseSensitive = false).search(content).size)
        assertEquals(listOf(2), ContentSearchEngine.literal("alpha", caseSensitive = true).search(content).map { it.lineNumber })
    }

    @Test
    fun regexReturnsLineNumbers() {
        val hits = ContentSearchEngine.regex("Task \\d+", caseSensitive = false)
            .search("Task 12\nnothing\nTask 345\nTask abc")
        assertEquals(listOf(1, 3), hits.map { it.lineNumber })
    }

    @Test
    fun invalidRegexReportsError() {
        val error = assertThrows(InvalidSearchException::class.java) {
            ContentSearchEngine.regex("[unclosed", caseSensitive = false)
        }
        assertTrue(error.message!!.contains("Invalid regex"))
    }

    @Test
    fun regexCaseSensitivity() {
        val content = "Alpha\nalpha"
        assertEquals(2, ContentSearchEngine.regex("alpha", caseSensitive = false).search(content).size)
        assertEquals(1, ContentSearchEngine.regex("alpha", caseSensitive = true).search(content).size)
    }

    @Test
    fun regexMatchingNothingVisibleStillReturnsTheLine() {
        assertEquals(1, ContentSearchEngine.regex("^", caseSensitive = false).search("alpha").size)
    }

    @Test
    fun hitsPerFileAreBounded() {
        val content = (1..50).joinToString("\n") { "match $it" }
        val engine = ContentSearchEngine.literal("match", caseSensitive = false)
        assertEquals(5, engine.search(content).size)
        assertEquals(3, engine.search(content, limit = 3).size)
    }

    @Test
    fun longLinesAreShortenedAroundTheMatch() {
        val line = "x".repeat(200) + "needle" + "y".repeat(200)
        val snippet = ContentSearchEngine.literal("needle", caseSensitive = false).search(line).single().snippet
        assertTrue(snippet.startsWith("…x"))
        assertTrue(snippet.endsWith("y…"))
        assertEquals(170, snippet.length)
    }

    @Test
    fun missingMatchReturnsEmpty() {
        assertTrue(ContentSearchEngine.literal("world", caseSensitive = false).search("hello").isEmpty())
    }
}
