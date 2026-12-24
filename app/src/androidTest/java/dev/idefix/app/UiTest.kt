package dev.idefix.app

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.idefix.app.domain.model.IndexState
import dev.idefix.app.domain.model.IndexedNote
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.SearchMode
import dev.idefix.app.domain.model.SearchOutcome
import dev.idefix.app.domain.model.SearchResult
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.domain.repository.SearchRepository
import dev.idefix.app.ui.SyncAction
import dev.idefix.app.ui.SyncStatus
import dev.idefix.app.ui.components.ListDetail
import dev.idefix.app.ui.components.LocalWide
import dev.idefix.app.ui.search.SearchScreen
import dev.idefix.app.ui.search.SearchViewModel
import dev.idefix.app.ui.tasks.TodoRow
import dev.idefix.app.ui.theme.IdefixTheme
import dev.idefix.app.ui.welcome.WelcomeScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class UiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val search = FakeSearchRepository()
    private var opened: Pair<NoteRef, Int?>? = null
    private var created: String? = null

    private fun showSearch() {
        val viewModel = SearchViewModel(
            search,
            FakeRecentFilesRepository(),
            FakeSettingsRepository(),
            MutableStateFlow(0L),
        )
        composeRule.setContent {
            val state by viewModel.state.collectAsState()
            IdefixTheme {
                SearchScreen(state, viewModel, onOpen = { note, line -> opened = note to line }, onCreate = { created = it })
            }
        }
    }

    private fun type(text: String) = composeRule.onNode(hasSetTextAction()).performTextInput(text)

    private fun waitForText(text: String) = composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun firstRunShowsWelcomeAndVaultActionInBothThemes() {
        var clicked = false
        var dark by mutableStateOf(true)
        composeRule.setContent {
            IdefixTheme(dark) { WelcomeScreen("Permission revoked") { clicked = true } }
        }
        composeRule.onNodeWithText("Permission revoked").assertIsDisplayed()
        composeRule.runOnIdle { dark = false }
        composeRule.onNodeWithText("Select vault folder").assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun todoCheckboxTogglesAndRowOpensEditor() {
        var toggled = false
        var clicked = false
        val due = LocalDate.now().plusDays(1).atTime(18, 0)
        composeRule.setContent {
            IdefixTheme {
                TodoRow(
                    TodoItem(3, 4, "Buy milk", "Oat milk, not soy.", completed = false, due),
                    onToggle = { toggled = true },
                    onClick = { clicked = true },
                )
            }
        }
        composeRule.onNodeWithText("Tomorrow 18:00").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Todo: Buy milk").assertIsOff().performClick()
        assertTrue(toggled)
        composeRule.onNodeWithText("Buy milk").performClick()
        assertTrue(clicked)
    }

    @Test
    fun completedTodoIsRenderedChecked() {
        composeRule.setContent {
            IdefixTheme { TodoRow(TodoItem(1, 1, "Finished", "", completed = true, due = null), {}, {}) }
        }
        composeRule.onNodeWithContentDescription("Todo: Finished").assertIsOn()
    }

    @Test
    fun syncActionDistinguishesActiveSyncAndFailure() {
        var cancelled = false
        var status by mutableStateOf(SyncStatus(IndexState.Running()))
        composeRule.setContent { IdefixTheme { SyncAction(status, onSync = {}, onCancel = { cancelled = true }) } }
        composeRule.onNodeWithContentDescription("Cancel sync").performClick()
        assertTrue(cancelled)

        composeRule.runOnIdle { status = SyncStatus(IndexState.Failed("No access")) }
        composeRule.onNodeWithContentDescription("Retry sync").assertIsDisplayed()

        composeRule.runOnIdle { status = SyncStatus(IndexState.Ready) }
        composeRule.onNodeWithContentDescription("Sync vault").assertIsDisplayed()
    }

    @Test
    fun wideLayoutKeepsTheListNextToTheDetail() {
        var wide by mutableStateOf(true)
        composeRule.setContent {
            IdefixTheme {
                CompositionLocalProvider(LocalWide provides wide) {
                    ListDetail(detailOpen = true, onBack = {}, list = { Text("List") }, detail = { Text("Detail") })
                }
            }
        }
        composeRule.onNodeWithText("Detail").assertIsDisplayed()
        composeRule.onNodeWithText("List").assertIsDisplayed()

        composeRule.runOnIdle { wide = false }
        composeRule.onNodeWithText("Detail").assertIsDisplayed()
        composeRule.onNodeWithText("List").assertDoesNotExist()
    }

    @Test
    fun firstKeyGSelectsGrepAndIsNotPartOfTheQuery() {
        showSearch()
        type("g")
        type("walrus")
        composeRule.waitUntil(timeoutMillis = 5_000) { search.lastQuery == "walrus" }
        assertEquals(SearchMode.TEXT, search.lastMode)
    }

    @Test
    fun firstKeyMSearchesTheModulPrefix() {
        showSearch()
        type("m")
        composeRule.waitUntil(timeoutMillis = 5_000) { search.lastQuery == "Modul_" }
        assertEquals(SearchMode.FILENAME, search.lastMode)
        assertEquals(true, search.lastPrefixOnly)
    }

    @Test
    fun firstKeyNCreatesASlugifiedNote() {
        showSearch()
        type("n")
        type("Über Größe")
        waitForText("Ueber_Groesse.md")
        composeRule.onNodeWithText("Ueber_Groesse.md").performClick()
        assertEquals("Ueber_Groesse", created)
    }

    @Test
    fun chipsSwitchTheSearchMode() {
        showSearch()
        type("walrus")
        composeRule.onNodeWithText("Exact").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { search.lastMode == SearchMode.LITERAL }
        assertEquals("walrus", search.lastQuery)
    }

    @Test
    fun searchInteractionShowsResultsAndOpensThem() {
        val result = SearchResult(9, "content://test/9", "Notes/Walrus.md", 3, "The \u0001walrus\u0002 dances at dawn.")
        search.results = listOf(result)
        showSearch()
        type("walrus")
        waitForText("Walrus.md")
        composeRule.onNodeWithText("The walrus dances at dawn.").assertIsDisplayed()
        composeRule.onNodeWithText("Walrus.md").performClick()
        assertEquals(result to 3, opened)
    }
}

private class FakeSearchRepository : SearchRepository {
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
