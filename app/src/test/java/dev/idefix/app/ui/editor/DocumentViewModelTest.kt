package dev.idefix.app.ui.editor

import dev.idefix.app.FakeRecentFilesRepository
import dev.idefix.app.Messages
import dev.idefix.app.domain.model.DocumentMode
import dev.idefix.app.domain.model.FolderInfo
import dev.idefix.app.domain.model.IndexResult
import dev.idefix.app.domain.model.IndexState
import dev.idefix.app.domain.model.IndexSummary
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.ScanResult
import dev.idefix.app.domain.model.VaultFile
import dev.idefix.app.domain.repository.IndexRepository
import dev.idefix.app.domain.repository.VaultRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val CONTENT = "line 1\nline 2\nline 3\n"

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val note = VaultFile("content://test/1", "Notes/Test.md")
    private val vault = FakeVaultRepository(mutableMapOf(note.uri to CONTENT))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        parseDocument: suspend (String) -> MarkdownDocument = { MarkdownDocument.parse(it) },
    ) = DocumentViewModel(
        vault,
        FakeIndexRepository(),
        FakeRecentFilesRepository(),
        Messages(),
        dispatcher,
        parseDocument,
    )

    private suspend fun openedInSource(viewModel: DocumentViewModel = viewModel()): DocumentViewModel {
        viewModel.open(note, mode = DocumentMode.SOURCE)
        viewModel.state.first { it.file != null }
        return viewModel
    }

    @Test
    fun openingASearchResultAtALineStillStartsInPreviewMode() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        viewModel.open(note, line = 3)
        val loaded = viewModel.state.first { it.selectionRequest != null }

        assertEquals(DocumentMode.PREVIEW, loaded.mode)
        assertEquals(CONTENT.indexOf("line 3"), loaded.cursorOffset)
        assertNotNull(loaded.preview)
    }

    @Test
    fun previewIsParsedOnceAndReusedWhenSwitchingFromSource() = runTest(dispatcher.scheduler) {
        val viewModel = openedInSource()
        assertNull(viewModel.state.value.preview)

        viewModel.setMode(DocumentMode.PREVIEW)
        val prepared = viewModel.state.first { it.preview != null }.preview
        assertEquals(CONTENT, prepared?.content)

        viewModel.setMode(DocumentMode.SOURCE)
        viewModel.setMode(DocumentMode.PREVIEW)
        advanceUntilIdle()

        assertSame(prepared, viewModel.state.value.preview)
        assertFalse(viewModel.state.value.isPreviewLoading)
    }

    @Test
    fun editingSourceThenSwitchingToPreviewReparsesTheEditedContent() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        viewModel.open(note)
        viewModel.state.first { it.preview != null }

        viewModel.setMode(DocumentMode.SOURCE)
        viewModel.onTextChanged("edited\n", 7)
        assertNull(viewModel.state.value.preview)

        viewModel.setMode(DocumentMode.PREVIEW)
        assertEquals("edited\n", viewModel.state.first { it.preview != null }.preview?.content)
    }

    @Test
    fun stalePreviewParseCannotLeaveTheLoadingFlagStuck() = runTest(dispatcher.scheduler) {
        val staleDocument = MarkdownDocument.parse("edited\n")
        val parseStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var parses = 0
        val viewModel = openedInSource(
            viewModel { content ->
                if (parses++ == 0) {
                    parseStarted.complete(Unit)
                    withContext(NonCancellable) { release.await() }
                    staleDocument
                } else {
                    MarkdownDocument.parse(content)
                }
            },
        )

        viewModel.onTextChanged("edited\n", 7)
        viewModel.setMode(DocumentMode.PREVIEW)
        parseStarted.await()
        assertTrue(viewModel.state.value.isPreviewLoading)

        viewModel.onTextChanged("edited again\n", 13)
        assertNull(viewModel.state.value.preview)
        assertTrue(viewModel.state.value.isPreviewLoading)

        release.complete(Unit)
        val settled = viewModel.state.first { !it.isPreviewLoading }
        advanceUntilIdle()

        assertEquals("edited again\n", settled.preview?.content)
        assertEquals("edited again\n", viewModel.state.value.preview?.content)
    }

    @Test
    fun savingWritesTheEditedContent() = runTest(dispatcher.scheduler) {
        val viewModel = openedInSource()
        viewModel.onTextChanged("edited\n", 7)
        viewModel.save()
        advanceUntilIdle()

        assertEquals("edited\n", vault.contents[note.uri])
        assertFalse(viewModel.state.value.isDirty)
    }

    @Test
    fun anExternalChangeIsNeverOverwrittenSilently() = runTest(dispatcher.scheduler) {
        val viewModel = openedInSource()
        viewModel.onTextChanged("mine\n", 5)
        vault.contents[note.uri] = CONTENT.replace("\n", "\r\n")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(CONTENT.replace("\n", "\r\n"), vault.contents[note.uri])
        assertEquals(CONTENT.replace("\n", "\r\n"), viewModel.state.value.conflictingContent)
        assertTrue(viewModel.state.value.isDirty)

        viewModel.overwriteConflict()
        advanceUntilIdle()
        assertEquals("mine\n", vault.contents[note.uri])
    }

    @Test
    fun leavingADirtyNoteAsksFirst() = runTest(dispatcher.scheduler) {
        val viewModel = openedInSource()
        viewModel.onTextChanged("edited\n", 7)

        viewModel.close()
        assertTrue(viewModel.state.value.confirmLeave)
        viewModel.stay()
        assertTrue(viewModel.state.value.isOpen)

        viewModel.close()
        viewModel.saveAndLeave()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isOpen)
        assertEquals("edited\n", vault.contents[note.uri])
    }

    @Test
    fun discardingLeavesTheFileUntouched() = runTest(dispatcher.scheduler) {
        val viewModel = openedInSource()
        viewModel.onTextChanged("edited\n", 7)
        viewModel.close()
        viewModel.discardAndLeave()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertEquals(CONTENT, vault.contents[note.uri])
    }

    @Test
    fun findStepsThroughMatchesAndWrapsAround() = runTest(dispatcher.scheduler) {
        val viewModel = openedInSource()
        viewModel.showFind()
        viewModel.setFindQuery("LINE")
        advanceUntilIdle()
        assertEquals(listOf(0, 7, 14), viewModel.state.value.find?.matches)

        viewModel.findPrevious()
        assertEquals(14, viewModel.state.value.cursorOffset)
        viewModel.findNext()
        assertEquals(0, viewModel.state.value.cursorOffset)
    }

    @Test
    fun aMissingNoteShowsAnError() = runTest(dispatcher.scheduler) {
        val viewModel = viewModel()
        viewModel.open(VaultFile("content://test/gone", "Gone.md"))
        advanceUntilIdle()

        assertEquals("Gone.md no longer exists", viewModel.state.value.error)
    }
}

private class FakeVaultRepository(val contents: MutableMap<String, String>) : VaultRepository {
    override val vault = MutableStateFlow<FolderInfo?>(null)

    override suspend fun open(uri: String): FolderInfo = error("Not used")
    override suspend fun scan(includeHidden: Boolean, onFile: (VaultFile) -> Unit): ScanResult = error("Not used")
    override suspend fun readText(note: NoteRef): String = contents.getValue(note.uri)
    override suspend fun writeText(note: NoteRef, content: String) {
        contents[note.uri] = content
    }
    override suspend fun createNote(folder: String, name: String, content: String): VaultFile = error("Not used")
    override suspend fun rename(note: NoteRef, newName: String): VaultFile = error("Not used")
    override suspend fun delete(note: NoteRef) = error("Not used")
    override suspend fun resolve(relativePath: String): VaultFile? = null
    override suspend fun locate(note: NoteRef): VaultFile? =
        VaultFile(note.uri, note.relativePath).takeIf { note.uri in contents }
}

private class FakeIndexRepository : IndexRepository {
    override val state = MutableStateFlow<IndexState>(IndexState.Idle)
    override val revision = MutableStateFlow(0L)

    override suspend fun rebuild(includeHidden: Boolean) = IndexResult()
    override suspend fun reconcile(includeHidden: Boolean) = IndexResult()
    override suspend fun reindex(note: NoteRef): Long = 1
    override suspend fun move(fileId: Long, target: VaultFile) = Unit
    override suspend fun remove(fileId: Long) = Unit
    override suspend fun clear() = Unit
    override suspend fun fileId(note: NoteRef): Long = 1
    override suspend fun summary() = IndexSummary()
    override fun cancel() = Unit
}
