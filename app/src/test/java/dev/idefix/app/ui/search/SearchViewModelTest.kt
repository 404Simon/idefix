package dev.idefix.app.ui.search

import dev.idefix.app.FakeRecentFilesRepository
import dev.idefix.app.FakeSettingsRepository
import dev.idefix.app.domain.model.IndexedNote
import dev.idefix.app.domain.model.SearchCommand
import dev.idefix.app.domain.model.SearchMode
import dev.idefix.app.domain.model.SearchOutcome
import dev.idefix.app.domain.model.SearchResult
import dev.idefix.app.domain.repository.SearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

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
    fun grepKeyIsConsumedAndArmsFullTextSearch() = runTest(dispatcher.scheduler) {
        val search = RecordingSearchRepository()
        val viewModel = viewModel(search)
        advanceUntilIdle()

        viewModel.setQuery("g")
        advanceUntilIdle()
        assertEquals("", viewModel.state.value.query)
        assertEquals(SearchMode.TEXT, viewModel.state.value.mode)
        assertFalse(viewModel.state.value.commandArmed)

        viewModel.setQuery("walrus")
        advanceUntilIdle()
        assertEquals("walrus", viewModel.state.value.query)
        assertEquals("walrus", search.lastQuery)
        assertEquals(SearchMode.TEXT, search.lastMode)
    }

    @Test
    fun filenameKeyIsTypedWhenFilenameModeIsAlreadyActive() = runTest(dispatcher.scheduler) {
        val search = RecordingSearchRepository()
        val viewModel = viewModel(search)
        advanceUntilIdle()

        // Filename is the default mode, so f is a normal query character here.
        viewModel.setQuery("f")
        advanceUntilIdle()
        assertEquals("f", viewModel.state.value.query)
        assertEquals(SearchMode.FILENAME, viewModel.state.value.mode)
        assertEquals("f", search.lastQuery)
        assertEquals(SearchMode.FILENAME, search.lastMode)
    }

    @Test
    fun filenameKeySwitchesBackFromFullTextAndIsConsumed() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(RecordingSearchRepository())
        advanceUntilIdle()

        viewModel.setQuery("g")
        advanceUntilIdle()
        assertEquals(SearchMode.TEXT, viewModel.state.value.mode)

        viewModel.rearmCommand()
        viewModel.setQuery("f")
        advanceUntilIdle()
        assertEquals("", viewModel.state.value.query)
        assertEquals(SearchMode.FILENAME, viewModel.state.value.mode)
    }

    @Test
    fun grepKeyIsTypedWhenFullTextModeIsAlreadyActive() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(RecordingSearchRepository())
        advanceUntilIdle()

        viewModel.setQuery("g")
        advanceUntilIdle()
        assertEquals(SearchMode.TEXT, viewModel.state.value.mode)

        viewModel.rearmCommand()
        viewModel.setQuery("g")
        advanceUntilIdle()
        assertEquals("g", viewModel.state.value.query)
        assertEquals(SearchMode.TEXT, viewModel.state.value.mode)
    }

    @Test
    fun modulKeyPresetsThePrefixAndUsesStrictPrefixSearch() = runTest(dispatcher.scheduler) {
        val search = RecordingSearchRepository()
        val viewModel = viewModel(search)
        advanceUntilIdle()

        viewModel.setQuery("m")
        advanceUntilIdle()
        assertEquals("Modul_", viewModel.state.value.query)
        assertEquals(SearchMode.FILENAME, viewModel.state.value.mode)
        assertTrue(viewModel.state.value.prefixOnly)
        assertEquals("Modul_", search.lastQuery)
        assertEquals(true, search.lastPrefixOnly)
    }

    @Test
    fun newNoteKeyTurnsTheQueryIntoASlugifiedTitle() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(RecordingSearchRepository())
        advanceUntilIdle()

        viewModel.setQuery("n")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.creatingNote)
        assertEquals("", viewModel.state.value.query)

        viewModel.setQuery("Über Größe")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.creatingNote)
        assertEquals("Ueber_Groesse", viewModel.state.value.newNoteName)
    }

    @Test
    fun aNormalFirstKeyStartsAFilenameSearchWithoutBeingConsumed() = runTest(dispatcher.scheduler) {
        val search = RecordingSearchRepository()
        val viewModel = viewModel(search)
        advanceUntilIdle()

        viewModel.setQuery("w")
        advanceUntilIdle()
        assertEquals("w", viewModel.state.value.query)
        assertEquals("w", search.lastQuery)
        assertEquals(SearchMode.FILENAME, search.lastMode)
    }

    @Test
    fun deletingTheLastCharacterResetsTheMode() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(RecordingSearchRepository())
        advanceUntilIdle()

        viewModel.setQuery("g")
        advanceUntilIdle()
        viewModel.setQuery("walrus")
        advanceUntilIdle()
        assertEquals(SearchMode.TEXT, viewModel.state.value.mode)

        viewModel.setQuery("")
        advanceUntilIdle()
        assertEquals(SearchMode.FILENAME, viewModel.state.value.mode)
        assertTrue(viewModel.state.value.commandArmed)
    }

    @Test
    fun backspaceOnAnEmptyFieldResetsTheActiveFilter() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(RecordingSearchRepository())
        advanceUntilIdle()

        viewModel.setQuery("g")
        advanceUntilIdle()
        assertEquals(SearchMode.TEXT, viewModel.state.value.mode)

        viewModel.resetFilter()
        advanceUntilIdle()
        assertEquals(SearchMode.FILENAME, viewModel.state.value.mode)
        assertTrue(viewModel.state.value.commandArmed)
    }

    @Test
    fun activeCommandFollowsTheSelectedMode() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(RecordingSearchRepository())
        advanceUntilIdle()
        assertEquals(SearchCommand.FILENAME, viewModel.state.value.activeCommand)

        viewModel.setQuery("g")
        advanceUntilIdle()
        assertEquals(SearchCommand.GREP, viewModel.state.value.activeCommand)

        viewModel.resetFilter()
        advanceUntilIdle()
        viewModel.setQuery("m")
        advanceUntilIdle()
        assertEquals(SearchCommand.MODUL, viewModel.state.value.activeCommand)

        viewModel.resetFilter()
        advanceUntilIdle()
        viewModel.setQuery("n")
        advanceUntilIdle()
        assertEquals(SearchCommand.NEW_NOTE, viewModel.state.value.activeCommand)
    }

    @Test
    fun clearingTheQueryRearmsTheCommandsAndDropsPrefixMode() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel(RecordingSearchRepository())
        advanceUntilIdle()

        viewModel.setQuery("m")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.prefixOnly)

        viewModel.setQuery("")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.commandArmed)
        assertFalse(viewModel.state.value.prefixOnly)
    }

    @Test
    fun indexChangesRefreshVisibleResultsAndKeepTheSelection() = runTest(dispatcher.scheduler) {
        val search = RecordingSearchRepository()
        search.results = List(3) { SearchResult(it.toLong(), "content://$it", "$it.md") }
        val revision = MutableStateFlow(0L)
        val viewModel = viewModel(search, revision)
        viewModel.setQuery("walrus")
        advanceUntilIdle()
        viewModel.moveSelection(2)

        search.results = search.results.take(2)
        revision.value++
        advanceUntilIdle()

        assertEquals(2, viewModel.state.value.results.size)
        assertEquals(1, viewModel.state.value.selectedIndex)
    }

    @Test
    fun choosingAModeSearchesTheCurrentQueryAgain() = runTest(dispatcher.scheduler) {
        val search = RecordingSearchRepository()
        val viewModel = viewModel(search)
        viewModel.setQuery("walrus")
        advanceUntilIdle()

        viewModel.setMode(SearchMode.REGEX)
        advanceUntilIdle()

        assertEquals("walrus", search.lastQuery)
        assertEquals(SearchMode.REGEX, search.lastMode)
    }

    private fun viewModel(search: RecordingSearchRepository, revision: Flow<Long> = MutableStateFlow(0L)) = SearchViewModel(
        searchRepository = search,
        recentFilesRepository = FakeRecentFilesRepository(),
        settingsRepository = FakeSettingsRepository(),
        indexRevision = revision,
    )
}

private class RecordingSearchRepository : SearchRepository {
    var results: List<SearchResult> = emptyList()
    var lastQuery: String? = null
    var lastMode: SearchMode? = null
    var lastPrefixOnly: Boolean? = null

    override suspend fun search(
        query: String,
        mode: SearchMode,
        caseSensitive: Boolean,
        prefixOnly: Boolean,
    ): SearchOutcome {
        lastQuery = query
        lastMode = mode
        lastPrefixOnly = prefixOnly
        return SearchOutcome(results)
    }

    override suspend fun notes(): List<IndexedNote> = emptyList()
}
