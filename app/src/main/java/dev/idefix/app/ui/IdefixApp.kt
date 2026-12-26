package dev.idefix.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Files
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.ListTodo
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotebookText
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Settings
import dev.idefix.app.AppContainer
import dev.idefix.app.domain.model.IndexState
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.ui.components.FadeIn
import dev.idefix.app.ui.components.FadeOut
import dev.idefix.app.ui.components.Frame
import dev.idefix.app.ui.components.IconAction
import dev.idefix.app.ui.components.ListDetail
import dev.idefix.app.ui.components.LoadingState
import dev.idefix.app.ui.components.LocalWide
import dev.idefix.app.ui.components.Spinner
import dev.idefix.app.ui.components.gentle
import dev.idefix.app.ui.components.pushEnter
import dev.idefix.app.ui.components.pushExit
import dev.idefix.app.ui.components.rememberDetail
import dev.idefix.app.ui.editor.DocumentDialogs
import dev.idefix.app.ui.editor.DocumentScreen
import dev.idefix.app.ui.editor.DocumentUiState
import dev.idefix.app.ui.editor.DocumentViewModel
import dev.idefix.app.ui.lectures.LecturesScreen
import dev.idefix.app.ui.lectures.LecturesViewModel
import dev.idefix.app.ui.search.FilesScreen
import dev.idefix.app.ui.search.SearchScreen
import dev.idefix.app.ui.search.SearchViewModel
import dev.idefix.app.ui.settings.SettingsScreen
import dev.idefix.app.ui.tasks.TasksScreen
import dev.idefix.app.ui.tasks.TasksViewModel
import dev.idefix.app.ui.theme.Label
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
private data object TasksRoute

@Serializable
private data object NotesRoute

@Serializable
private data object LecturesRoute

@Serializable
private data object FilesRoute

@Serializable
private data object SettingsRoute

private enum class Tab(val label: String, val icon: ImageVector, val route: Any) {
    TASKS("Tasks", Lucide.ListTodo, TasksRoute),
    NOTES("Notes", Lucide.NotebookText, NotesRoute),
    LECTURES("Lectures", Lucide.GraduationCap, LecturesRoute),
}

private val WideWidth = 600.dp

@Composable
fun IdefixApp(app: AppContainer, state: AppUiState, viewModel: AppViewModel) {
    val snackbars = remember { SnackbarHostState() }
    val vaultPicker = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        uri?.let { viewModel.selectVault(it.toString()) }
    }
    val lecturePicker = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        uri?.let { viewModel.selectLectures(it.toString()) }
    }
    LaunchedEffect(Unit) {
        app.messages.flow.collect { message ->
            snackbars.currentSnackbarData?.dismiss()
            launch { snackbars.showSnackbar(message) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(LocalPalette.current.frame)) {
        when (state.startup) {
            Startup.Loading -> LoadingState(Modifier.align(Alignment.Center))
            is Startup.Welcome -> WelcomeScreen(state.startup.error) { vaultPicker.launch(null) }
            Startup.Ready -> CompositionLocalProvider(LocalWide provides (maxWidth >= WideWidth)) {
                Shell(app, viewModel, { vaultPicker.launch(null) }, { lecturePicker.launch(null) })
            }
        }
        SnackbarHost(
            snackbars,
            Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom = 64.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shell(
    app: AppContainer,
    viewModel: AppViewModel,
    onSelectVault: () -> Unit,
    onSelectLectures: () -> Unit,
) {
    val nav = rememberNavController()
    val wide = LocalWide.current
    val documents = viewModel { DocumentViewModel(app.vault, app.index, app.recents, app.messages) }
    val document = documents.state.collectAsStateWithLifecycle()
    val documentOpen by remember { derivedStateOf { document.value.isOpen } }
    val entry by nav.currentBackStackEntryAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.TASKS) }
    LaunchedEffect(entry) { Tab.entries.firstOrNull { entry.isAt(it) }?.let { tab = it } }
    val readingNote = entry.isAt(Tab.NOTES) && documentOpen
    var focusSearch by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun openSearch() {
        if (!wide && documentOpen) documents.close()
        nav.switchTo(Tab.NOTES)
        focusSearch = true
    }

    Column(
        Modifier.fillMaxSize().focusRequester(focus).focusable()
            .onPreviewKeyEvent { handleShortcut(it, documents, readingNote, ::openSearch) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .imePadding(),
    ) {
        Row(
            Modifier.weight(1f).then(
                if (wide) Modifier.statusBarsPadding().navigationBarsPadding().padding(end = 8.dp, bottom = 8.dp) else Modifier,
            ),
        ) {
            if (wide) Rail(tab, nav::switchTo)
            Pages(app, viewModel, nav, documents, onSelectVault, onSelectLectures, focusSearch) { focusSearch = false }
        }
        if (!wide && !readingNote && !WindowInsets.isImeVisible) TabBar(tab, nav::switchTo)
    }
    DocumentDialogs(documents)
}

@Composable
private fun Pages(
    app: AppContainer,
    viewModel: AppViewModel,
    nav: NavHostController,
    documents: DocumentViewModel,
    onSelectVault: () -> Unit,
    onSelectLectures: () -> Unit,
    focusSearch: Boolean,
    onSearchFocused: () -> Unit,
) {
    val tasks = viewModel { TasksViewModel(app.todos, app.sync, app.messages, app.index.revision) }
    val search = viewModel { SearchViewModel(app.search, app.recents, app.settings, app.index.revision) }
    val lectures = viewModel { LecturesViewModel(app.lectures) }
    val settingsAction = @Composable { IconAction(Lucide.Settings, "Settings", { nav.push(SettingsRoute) }) }
    val syncActions: @Composable RowScope.() -> Unit = {
        val state by viewModel.state.collectAsStateWithLifecycle()
        SyncAction(state.sync, viewModel::reconcile, viewModel::cancelIndexing)
        settingsAction()
    }
    val openNote = { note: NoteRef, line: Int? ->
        nav.switchTo(Tab.NOTES)
        documents.open(note, line)
    }

    NavHost(
        nav,
        TasksRoute,
        enterTransition = { if (targetState.isTab()) FadeIn else pushEnter(back = false) },
        exitTransition = { if (targetState.isTab()) ExitTransition.KeepUntilTransitionsFinished else pushExit(back = false) },
        popEnterTransition = { if (initialState.isTab()) EnterTransition.None else pushEnter(back = true) },
        popExitTransition = { if (initialState.isTab()) FadeOut else pushExit(back = true) },
    ) {
        composable<TasksRoute> {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val tasksState by tasks.state.collectAsStateWithLifecycle()
            TasksScreen(tasksState, tasks, state.sync.index.isRunning, viewModel::reconcile, syncActions)
        }
        composable<NotesRoute> {
            val document by documents.state.collectAsStateWithLifecycle()
            val searchState by search.state.collectAsStateWithLifecycle()
            ListDetail(
                detailOpen = document.isOpen,
                onBack = { if (document.find == null) documents.close() else documents.hideFind() },
                backClosesDetail = document.find == null && !document.isDirty,
                list = {
                    SearchScreen(searchState, search, openNote, documents::create, focusSearch, onSearchFocused) {
                        IconAction(Lucide.Files, "All notes", { nav.push(FilesRoute) })
                        syncActions()
                    }
                },
                detail = {
                    DocumentScreen(rememberDetail(document.takeIf { it.isOpen }) ?: DocumentUiState(), documents)
                },
            )
        }
        composable<LecturesRoute> {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val lecturesState by lectures.state.collectAsStateWithLifecycle()
            LecturesScreen(
                lecturesState,
                lectures,
                configured = state.settings.lectureUri != null,
                available = state.lectures != null,
                onSelectLectures,
                app.messages::show,
            ) { settingsAction() }
        }
        composable<FilesRoute> {
            val state by viewModel.state.collectAsStateWithLifecycle()
            Frame {
                FilesScreen(
                    app.search,
                    state.sync.summary,
                    onOpen = { openNote(it, null) },
                    onCreate = {
                        nav.switchTo(Tab.NOTES)
                        documents.create(it)
                    },
                    onBack = nav::popBackStack,
                )
            }
        }
        composable<SettingsRoute> {
            val state by viewModel.state.collectAsStateWithLifecycle()
            Frame { SettingsScreen(state, viewModel, onSelectVault, onSelectLectures, onBack = nav::popBackStack) }
        }
    }
}

@Composable
fun SyncAction(sync: SyncStatus, onSync: () -> Unit, onCancel: () -> Unit) {
    val running = sync.index.isRunning
    when {
        running -> Box(contentAlignment = Alignment.Center) {
            IconAction(Lucide.RefreshCw, "Cancel sync", onCancel, iconSize = 0.dp)
            Spinner()
        }
        sync.busy -> Spinner(Modifier.padding(12.dp))
        sync.index is IndexState.Failed ->
            IconAction(Lucide.CircleAlert, "Retry sync", onSync, color = LocalPalette.current.danger)
        else -> IconAction(Lucide.RefreshCw, "Sync vault", onSync)
    }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) = Row(
    Modifier.fillMaxWidth().background(LocalPalette.current.background).navigationBarsPadding().padding(horizontal = 8.dp),
) {
    Tab.entries.forEach { TabItem(it, it == selected, Modifier.weight(1f)) { onSelect(it) } }
}

@Composable
private fun Rail(selected: Tab, onSelect: (Tab) -> Unit) = Column(
    Modifier.width(80.dp).padding(top = 8.dp),
    Arrangement.spacedBy(8.dp),
) {
    Tab.entries.forEach { TabItem(it, it == selected, Modifier.fillMaxWidth()) { onSelect(it) } }
}

@Composable
private fun TabItem(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val highlight by animateFloatAsState(if (selected) 1f else 0f, gentle(), label = "tab")
    val icon = rememberVectorPainter(tab.icon)
    Column(
        modifier.selectable(selected, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick)
            .padding(top = 8.dp, bottom = 6.dp),
        Arrangement.spacedBy(2.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(60.dp).height(30.dp), Alignment.Center) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = highlight
                    scaleX = lerp(0.5f, 1f, highlight)
                }.background(palette.primary, CircleShape),
            )
            Icon(icon, { lerp(palette.muted, palette.onPrimary, highlight) }, null, Modifier.size(20.dp))
        }
        BasicText(tab.label, style = Label, color = { lerp(palette.muted, palette.foreground, highlight) })
    }
}

private fun NavHostController.switchTo(tab: Tab) {
    if (currentBackStackEntry?.isTab() == false) popBackStack()
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.push(route: Any) = navigate(route) { launchSingleTop = true }

private fun NavBackStackEntry?.isAt(tab: Tab): Boolean = this?.destination?.hasRoute(tab.route::class) == true

private fun NavBackStackEntry.isTab(): Boolean = Tab.entries.any { isAt(it) }

private fun handleShortcut(
    event: KeyEvent,
    documents: DocumentViewModel,
    readingNote: Boolean,
    openSearch: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    when {
        event.isCtrlPressed && event.key == Key.K -> openSearch()
        !readingNote -> return false
        event.isCtrlPressed && event.key == Key.S -> documents.save()
        event.isCtrlPressed && event.key == Key.F -> documents.showFind()
        event.key == Key.Escape -> if (documents.state.value.find == null) documents.close() else documents.hideFind()
        else -> return false
    }
    return true
}
