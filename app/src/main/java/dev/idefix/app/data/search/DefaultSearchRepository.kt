package dev.idefix.app.data.search

import android.database.SQLException
import dev.idefix.app.data.database.FileDao
import dev.idefix.app.data.database.FileEntity
import dev.idefix.app.data.database.FtsDao
import dev.idefix.app.domain.model.IndexedNote
import dev.idefix.app.domain.model.SearchMode
import dev.idefix.app.domain.model.SearchOutcome
import dev.idefix.app.domain.model.SearchResult
import dev.idefix.app.domain.repository.IndexRepository
import dev.idefix.app.domain.repository.SearchRepository
import dev.idefix.app.domain.search.ContentSearchEngine
import dev.idefix.app.domain.search.FilenameMatcher
import dev.idefix.app.domain.search.FtsQueryBuilder
import dev.idefix.app.domain.search.InvalidSearchException
import dev.idefix.app.util.MarkdownLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.time.measureTimedValue

private const val RESULT_LIMIT = 100
private const val PAGE_SIZE = 20

class DefaultSearchRepository(
    private val fileDao: FileDao,
    private val ftsDao: FtsDao,
    private val index: IndexRepository,
) : SearchRepository {

    private class Listing(val revision: Long, val notes: List<IndexedNote>)

    @Volatile
    private var listing: Listing? = null

    override suspend fun search(
        query: String,
        mode: SearchMode,
        caseSensitive: Boolean,
        prefixOnly: Boolean,
    ): SearchOutcome = withContext(Dispatchers.Default) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext SearchOutcome()
        try {
            val (results, duration) = measureTimedValue {
                when (mode) {
                    SearchMode.FILENAME -> filenameSearch(trimmed, prefixOnly)
                    SearchMode.TEXT -> fullTextSearch(trimmed)
                    SearchMode.LITERAL -> contentSearch(ContentSearchEngine.literal(trimmed, caseSensitive))
                    SearchMode.REGEX -> contentSearch(ContentSearchEngine.regex(trimmed, caseSensitive))
                }
            }
            SearchOutcome(results, durationMs = duration.inWholeMilliseconds)
        } catch (e: InvalidSearchException) {
            SearchOutcome(error = e.message)
        } catch (e: SQLException) {
            SearchOutcome(error = "Search failed: ${e.message}")
        }
    }

    override suspend fun notes(): List<IndexedNote> = withContext(Dispatchers.Default) {
        val revision = index.revision.value
        listing?.takeIf { it.revision == revision && !index.state.value.isRunning }?.let { return@withContext it.notes }
        fileDao.getAll()
            .map { IndexedNote(it.id, it.uri, it.relativePath, it.lastModified) }
            .also { listing = Listing(revision, it) }
    }

    private suspend fun filenameSearch(query: String, prefixOnly: Boolean): List<SearchResult> = notes()
        .filter { !prefixOnly || it.filename.startsWith(query, ignoreCase = true) }
        .map {
            currentCoroutineContext().ensureActive()
            it to FilenameMatcher.score(query, it.filename, it.relativePath)
        }
        .filter { (_, score) -> score >= FilenameMatcher.MIN_SCORE }
        .sortedByDescending { (_, score) -> score }
        .take(RESULT_LIMIT)
        .map { (note) -> SearchResult(note.fileId, note.uri, note.relativePath, lastModified = note.lastModified) }

    private suspend fun fullTextSearch(query: String): List<SearchResult> {
        val built = FtsQueryBuilder.build(query)
        val match = built.query ?: throw InvalidSearchException(built.error ?: "Invalid search")
        return ftsDao.search(match, RESULT_LIMIT).map { (file, snippet) ->
            val content = ftsDao.contentFor(file.id).orEmpty()
            file.toResult(built.plainTerms.mapNotNull { MarkdownLines.findLine(content, it) }.minOrNull(), snippet)
        }
    }

    private suspend fun contentSearch(engine: ContentSearchEngine): List<SearchResult> {
        val results = ArrayList<SearchResult>()
        var afterId = 0L
        while (results.size < RESULT_LIMIT) {
            val page = ftsDao.contentPage(afterId, PAGE_SIZE)
            for ((file, content) in page) {
                currentCoroutineContext().ensureActive()
                engine.search(content, RESULT_LIMIT - results.size)
                    .mapTo(results) { file.toResult(it.lineNumber, it.snippet) }
            }
            if (page.size < PAGE_SIZE) break
            afterId = page.last().file.id
        }
        return results
    }

    private fun FileEntity.toResult(line: Int?, snippet: String) =
        SearchResult(id, uri, relativePath, line, snippet, lastModified)
}
