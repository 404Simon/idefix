package dev.idefix.app.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import dev.idefix.app.domain.model.TodoDraft
import dev.idefix.app.domain.model.TodoItem
import dev.idefix.app.ui.components.BottomSheet
import dev.idefix.app.ui.components.ButtonStyle
import dev.idefix.app.ui.components.Field
import dev.idefix.app.ui.components.IconAction
import dev.idefix.app.ui.components.Pill
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.poster
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

private const val DEFAULT_DUE_HOUR = 9

private enum class DueStep { DATE, TIME }

@Composable
fun TodoEditorSheet(todo: TodoItem?, onSave: (TodoDraft) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val title = rememberTextFieldState(todo?.title.orEmpty())
    val body = rememberTextFieldState(todo?.body.orEmpty())
    var due by remember { mutableStateOf(todo?.due) }
    var choosingDue by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    BottomSheet(onDismiss) { close ->
        if (todo == null) LaunchedEffect(Unit) { focus.requestFocus() }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Text(if (todo == null) "New todo" else "Edit todo", style = poster(36.sp))
            Field(title, "Title", Modifier.focusRequester(focus))
            Field(body, "Details", lines = 3..8)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    due?.let(::formatDue) ?: "Add due date",
                    {
                        keyboard?.hide()
                        choosingDue = true
                    },
                    icon = Lucide.CalendarClock,
                    style = ButtonStyle.OUTLINE,
                )
                if (due != null) IconAction(Lucide.X, "Clear due date", { due = null })
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (todo != null) {
                    Pill(
                        "Delete",
                        { close(onDelete) },
                        icon = Lucide.Trash2,
                        style = ButtonStyle.GHOST,
                        color = LocalPalette.current.danger,
                    )
                }
                Spacer(Modifier.weight(1f))
                Pill(
                    "Save",
                    { close { onSave(TodoDraft(title.text.trim().toString(), body.text.trim().toString(), due)) } },
                    enabled = title.text.isNotBlank(),
                )
            }
        }
    }
    if (choosingDue) {
        DuePicker(due, onPick = { due = it }, onDismiss = { choosingDue = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DuePicker(due: LocalDateTime?, onPick: (LocalDateTime) -> Unit, onDismiss: () -> Unit) {
    var step by remember { mutableStateOf(DueStep.DATE) }
    val date = rememberDatePickerState((due?.toLocalDate() ?: LocalDate.now()).toUtcMillis())
    val time = rememberTimePickerState(due?.hour ?: DEFAULT_DUE_HOUR, due?.minute ?: 0, is24Hour = true)
    when (step) {
        DueStep.DATE -> DatePickerDialog(
            onDismiss,
            confirmButton = { Pill("Next", { step = DueStep.TIME }, enabled = date.selectedDateMillis != null) },
            dismissButton = { Pill("Cancel", onDismiss, style = ButtonStyle.GHOST) },
        ) { DatePicker(date) }

        DueStep.TIME -> AlertDialog(
            onDismiss,
            title = { Text("Due time", style = poster(32.sp)) },
            text = { TimePicker(time) },
            confirmButton = {
                Pill("Set", {
                    date.selectedDateMillis?.let { onPick(it.toUtcDate().atTime(time.hour, time.minute)) }
                    onDismiss()
                })
            },
            dismissButton = { Pill("Back", { step = DueStep.DATE }, style = ButtonStyle.GHOST) },
        )
    }
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
