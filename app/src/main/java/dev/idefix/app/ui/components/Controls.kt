package dev.idefix.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import dev.idefix.app.ui.theme.Body
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Palette
import dev.idefix.app.ui.theme.SmallStrong

enum class ButtonStyle { PRIMARY, OUTLINE, GHOST }

@Composable
fun Pill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: ButtonStyle = ButtonStyle.PRIMARY,
    enabled: Boolean = true,
    color: Color = style.content(LocalPalette.current),
    hint: String? = null,
) {
    val palette = LocalPalette.current
    val content = if (enabled) color else color.copy(alpha = 0.5f)
    val fill by animateColorAsState(style.fill(palette), gentle(), label = "pill")
    Row(
        modifier.pressable(CircleShape, enabled, onClick).height(38.dp).background(fill).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.size(18.dp), content) }
        Text(label, color = content, style = SmallStrong, maxLines = 1)
        hint?.let { Text(it, color = content.copy(alpha = 0.55f), style = SmallStrong) }
    }
}

private fun ButtonStyle.fill(palette: Palette) = when (this) {
    ButtonStyle.PRIMARY -> palette.primary
    ButtonStyle.OUTLINE -> palette.foreground.copy(alpha = 0.1f)
    ButtonStyle.GHOST -> Color.Transparent
}

private fun ButtonStyle.content(palette: Palette) =
    if (this == ButtonStyle.PRIMARY) palette.onPrimary else palette.foreground

@Composable
fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    style: ButtonStyle = ButtonStyle.GHOST,
    color: Color = style.content(LocalPalette.current),
    enabled: Boolean = true,
) {
    val fill by animateColorAsState(style.fill(LocalPalette.current), gentle(), label = "button")
    Box(modifier.pressable(CircleShape, enabled, onClick).size(size).background(fill), Alignment.Center) {
        AnimatedContent(icon, transitionSpec = { swap() }, label = label) {
            Icon(it, label, Modifier.size(iconSize), if (enabled) color else color.copy(alpha = 0.35f))
        }
    }
}

@Composable
fun Spinner(modifier: Modifier = Modifier, color: Color = LocalContentColor.current, size: Dp = 20.dp) =
    CircularProgressIndicator(modifier.size(size), color, strokeWidth = 2.dp)

@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Switch(
        on,
        onChange,
        Modifier.semantics { contentDescription = label },
        colors = SwitchDefaults.colors(
            checkedThumbColor = palette.onPrimary,
            uncheckedTrackColor = palette.foreground.copy(alpha = 0.1f),
        ),
    )
}

@Composable
fun Line(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    style: androidx.compose.ui.text.TextStyle = Body,
) = Text(text, modifier, color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun Field(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    lines: IntRange = 1..1,
    action: ImeAction = ImeAction.Default,
    onAction: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val multiline = lines.last > 1
    BasicTextField(
        state,
        modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = placeholder },
        textStyle = Body.copy(color = LocalPalette.current.foreground),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = action),
        onKeyboardAction = if (multiline) null else KeyboardActionHandler { onAction() },
        lineLimits = if (multiline) TextFieldLineLimits.MultiLine(lines.first, lines.last) else TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(LocalPalette.current.tint),
        decorator = { input -> FieldFrame(focused, state.text.isEmpty(), placeholder, multiline = multiline, input = input) },
    )
}

@Composable
fun SearchField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    revision: Int = 0,
    onSubmit: () -> Unit = {},
) {
    val field = rememberTextFieldState(value)
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(revision) { field.setTextAndPlaceCursorAtEnd(value) }
    BasicTextField(
        field,
        modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        inputTransformation = {
            val typed = toString()
            val accepted = if (originalText.contentEquals(typed)) typed else onValueChange(typed)
            if (accepted != typed) {
                replace(0, length, accepted)
                placeCursorAtEnd()
            }
        },
        textStyle = Body.copy(color = LocalPalette.current.foreground),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        onKeyboardAction = { onSubmit() },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(LocalPalette.current.tint),
        decorator = { input ->
            FieldFrame(focused, field.text.isEmpty(), placeholder, leading = Lucide.Search, input = input) {
                if (field.text.isNotEmpty()) {
                    val clear = {
                        field.clearText()
                        onClear()
                    }
                    IconAction(Lucide.X, "Clear search", clear, size = 40.dp)
                }
            }
        },
    )
}

@Composable
private fun FieldFrame(
    focused: Boolean,
    empty: Boolean,
    placeholder: String,
    leading: ImageVector? = null,
    multiline: Boolean = false,
    input: @Composable () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val palette = LocalPalette.current
    val shape = if (multiline) RoundedCornerShape(24.dp) else CircleShape
    val outline by animateColorAsState(if (focused) palette.tint else Color.Transparent, gentle(), label = "field")
    Row(
        Modifier.defaultMinSize(minHeight = 48.dp)
            .background(palette.foreground.copy(alpha = 0.08f), shape)
            .border(2.dp, outline, shape)
            .padding(start = 18.dp, end = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        leading?.let { Icon(it, null, Modifier.size(20.dp), palette.muted) }
        Box(Modifier.weight(1f).padding(vertical = if (multiline) 13.dp else 0.dp)) {
            if (empty) Text(placeholder, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            input()
        }
        trailing()
    }
}
