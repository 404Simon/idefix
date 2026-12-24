package dev.idefix.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Small
import dev.idefix.app.ui.theme.poster
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        content { then ->
            scope.launch {
                sheet.hide()
                onDismiss()
                then()
            }
        }
    }
}

@Composable
fun SheetAction(icon: ImageVector, label: String, color: Color = LocalPalette.current.foreground, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).height(52.dp).padding(horizontal = 24.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
) {
    Icon(icon, null, Modifier.size(20.dp), color)
    Text(label, color = color)
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    alternative: String? = null,
    onAlternative: () -> Unit = {},
) = AlertDialog(
    onDismiss,
    title = { Text(title, style = poster(32.sp)) },
    text = { Text(message) },
    confirmButton = { Pill(confirm, onConfirm) },
    dismissButton = {
        Row {
            Pill("Cancel", onDismiss, style = ButtonStyle.GHOST)
            alternative?.let {
                Pill(it, onAlternative, style = ButtonStyle.GHOST, color = LocalPalette.current.danger)
            }
        }
    },
)

@Composable
fun NameDialog(
    title: String,
    placeholder: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    hint: String? = null,
) {
    val field = remember { TextFieldState(initial, TextRange(0, initial.substringBeforeLast('.').length)) }
    val focus = remember { FocusRequester() }
    val name = field.text.trim().toString()
    val submit = {
        if (name.isNotEmpty()) {
            onDismiss()
            onSubmit(name)
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismiss,
        title = { Text(title, style = poster(32.sp)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(field, placeholder, Modifier.focusRequester(focus), action = ImeAction.Done, onAction = submit)
                hint?.let { Text(it, color = LocalPalette.current.muted, style = Small) }
            }
        },
        confirmButton = { Pill("Save", submit, enabled = name.isNotEmpty()) },
        dismissButton = { Pill("Cancel", onDismiss, style = ButtonStyle.GHOST) },
    )
}
