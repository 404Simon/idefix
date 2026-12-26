package dev.idefix.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ListTodo
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.domain.model.TodoList
import dev.idefix.app.ui.components.ButtonStyle
import dev.idefix.app.ui.components.ConfirmDialog
import dev.idefix.app.ui.components.EmptyState
import dev.idefix.app.ui.components.IconAction
import dev.idefix.app.ui.components.ListDetail
import dev.idefix.app.ui.components.LoadingState
import dev.idefix.app.ui.components.LocalWide
import dev.idefix.app.ui.components.NameDialog
import dev.idefix.app.ui.components.Page
import dev.idefix.app.ui.components.Pill
import dev.idefix.app.ui.components.SectionTitle
import dev.idefix.app.ui.components.Tile
import dev.idefix.app.ui.components.count
import dev.idefix.app.ui.components.facts
import dev.idefix.app.ui.components.pressable
import dev.idefix.app.ui.components.rememberDetail
import dev.idefix.app.ui.components.wide
import dev.idefix.app.ui.theme.Body
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Small
import dev.idefix.app.ui.theme.SmallStrong
import dev.idefix.app.ui.theme.Toned
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val CheckInset = 10.dp
private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val DAY = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun TasksScreen(
    state: TasksUiState,
    viewModel: TasksViewModel,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val wide = LocalWide.current
    var namingList by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<TodoList?>(null) }
    var editing by remember { mutableStateOf<EditedTodo?>(null) }

    LaunchedEffect(wide, state.lists, state.selectedList) {
        if (wide && state.selectedList == null) state.lists.firstOrNull()?.let(viewModel::selectList)
    }

    ListDetail(
        detailOpen = state.selectedList != null,
        onBack = viewModel::closeList,
        list = {
            Page(
                "Tasks",
                meta = count(state.lists.size, "list"),
                refreshing = refreshing,
                onRefresh = onRefresh,
                columns = GridCells.Adaptive(150.dp),
                actions = {
                    IconAction(Lucide.Plus, "New list", { namingList = true })
                    actions()
                },
            ) { lists(state, viewModel::selectList) { namingList = true } }
        },
        detail = {
            val list = rememberDetail(state.selectedList)
            if (list == null) {
                EmptyState(Lucide.ListTodo, "Select a list", "Choose a todo list on the left.")
            } else {
                ListTone(list) {
                    TodoPage(list, state, viewModel, refreshing, onRefresh, { deleting = list }) { editing = EditedTodo(it) }
                }
            }
        },
    )

    if (namingList) {
        NameDialog(
            "New list",
            "List name",
            viewModel::createList,
            onDismiss = { namingList = false },
            hint = "“job” creates job.TODO.md in the vault.",
        )
    }
    deleting?.let { list ->
        ConfirmDialog(
            "Delete ${list.name}?",
            "${list.filename} is deleted from the vault with ${count(list.tasks.size, "todo")}. This cannot be undone.",
            "Delete",
            onConfirm = {
                deleting = null
                viewModel.deleteList(list)
            },
            onDismiss = { deleting = null },
        )
    }
    editing?.let { (todo) ->
        TodoEditorSheet(
            todo,
            onSave = { viewModel.saveTask(todo, it) },
            onDelete = { todo?.let(viewModel::deleteTask) },
            onDismiss = { editing = null },
        )
    }
}

private data class EditedTodo(val todo: TodoItem?)

private fun LazyGridScope.lists(state: TasksUiState, onSelect: (TodoList) -> Unit, onCreate: () -> Unit) {
    if (state.lists.isEmpty()) {
        wide {
            if (state.isLoading) {
                LoadingState()
            } else {
                EmptyState(Lucide.ListTodo, "No todo lists", "Lists are TODO.md and *.TODO.md files in your vault.") {
                    Pill("Create list", onCreate, icon = Lucide.Plus)
                }
            }
        }
    }
    items(state.lists, key = { it.relativePath }) { list ->
        ListTile(
            list,
            selected = LocalWide.current && list.relativePath == state.selectedList?.relativePath,
            enabled = list.relativePath != state.creatingListPath,
            modifier = Modifier.animateItem(),
        ) { onSelect(list) }
    }
}

@Composable
private fun ListTone(list: TodoList, content: @Composable () -> Unit) =
    if (list.isMain) content() else Toned(list.name, content)

@Composable
private fun ListTile(list: TodoList, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) =
    ListTone(list) {
        Tile(list.name, selected, onClick, modifier, enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (list.openCount == 0) "All done" else "${list.openCount} open", style = SmallStrong)
                if (list.overdueCount > 0) {
                    Text("${list.overdueCount} overdue", color = LocalPalette.current.danger, style = SmallStrong)
                }
            }
        }
    }

@Composable
private fun TodoPage(
    list: TodoList,
    state: TasksUiState,
    viewModel: TasksViewModel,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
    onEdit: (TodoItem?) -> Unit,
) = Box(Modifier.fillMaxSize()) {
    val (done, open) = state.visible(list.tasks).partition { it.completed }
    val overdue = list.overdueCount.takeIf { it > 0 }?.let { "$it overdue" }
    Page(
        list.name,
        meta = facts("${list.openCount} open", overdue),
        onBack = if (LocalWide.current) null else viewModel::closeList,
        refreshing = refreshing,
        onRefresh = onRefresh,
        actions = {
            Pill(
                "Hide future",
                { viewModel.setHideFuture(!state.hideFuture) },
                style = if (state.hideFuture) ButtonStyle.PRIMARY else ButtonStyle.OUTLINE,
            )
            IconAction(Lucide.Trash2, "Delete list", onDelete)
        },
    ) {
        if (open.isEmpty() && done.isEmpty()) {
            wide {
                EmptyState(
                    Lucide.ListTodo,
                    if (list.tasks.isEmpty()) "No todos yet" else "Nothing due",
                    if (list.tasks.isEmpty()) "Add the first one with the plus button." else "Future todos are hidden.",
                )
            }
        }
        todos(open, viewModel, state, onEdit)
        if (done.isNotEmpty()) wide("done") { SectionTitle("Done", Modifier.animateItem()) }
        todos(done, viewModel, state, onEdit)
    }
    IconAction(
        Lucide.Plus,
        "Add todo",
        { onEdit(null) },
        Modifier.align(Alignment.BottomEnd).padding(20.dp),
        size = 60.dp,
        iconSize = 26.dp,
        style = ButtonStyle.PRIMARY,
    )
}

private fun LazyGridScope.todos(
    todos: List<TodoItem>,
    viewModel: TasksViewModel,
    state: TasksUiState,
    onEdit: (TodoItem) -> Unit,
) = items(todos, key = { it.startLine }, contentType = { "todo" }) { todo ->
    TodoRow(todo, { viewModel.toggle(todo) }, { if (state.canEdit(todo)) onEdit(todo) }, Modifier.animateItem())
}

@Composable
fun TodoRow(todo: TodoItem, onToggle: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Row(modifier.fillMaxWidth().pressable(RoundedCornerShape(14.dp), onClick = onClick)) {
        CheckCircle(todo, onToggle)
        Column(
            Modifier.weight(1f).padding(top = 11.dp, bottom = 8.dp, end = 8.dp),
            Arrangement.spacedBy(3.dp),
        ) {
            Text(
                todo.title.ifBlank { "Untitled" },
                color = if (todo.completed) palette.muted else palette.foreground,
                style = Body,
                textDecoration = if (todo.completed) TextDecoration.LineThrough else null,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (todo.body.isNotBlank()) {
                Text(todo.body, color = palette.muted, style = Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            todo.due?.let { due ->
                val color = when {
                    todo.isOverdue() -> palette.danger
                    todo.completed -> palette.muted
                    else -> palette.tint
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.CalendarClock, null, Modifier.size(14.dp), color)
                    Text(formatDue(due), color = color, style = SmallStrong)
                }
            }
        }
    }
}

@Composable
private fun CheckCircle(todo: TodoItem, onToggle: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        Modifier.offset(x = -CheckInset).size(44.dp).clip(CircleShape)
            .toggleable(todo.completed, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = "Todo: ${todo.title}" },
        Alignment.Center,
    ) {
        Box(
            Modifier.size(24.dp)
                .background(if (todo.completed) palette.primary else Color.Transparent, CircleShape)
                .border(2.dp, if (todo.completed) palette.primary else palette.muted, CircleShape),
            Alignment.Center,
        ) {
            if (todo.completed) Icon(Lucide.Check, null, Modifier.size(15.dp), palette.onPrimary)
        }
    }
}

fun formatDue(due: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String {
    val day = when (ChronoUnit.DAYS.between(now.toLocalDate(), due.toLocalDate())) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        else -> due.format(DAY)
    }
    return "$day ${due.format(TIME)}"
}
