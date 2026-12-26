package dev.idefix.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.mikepenz.markdown.compose.MarkdownElement
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.markdownPadding
import dev.idefix.app.domain.repository.ScrollPosition
import dev.idefix.app.ui.theme.Body
import dev.idefix.app.ui.theme.Label
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Mono
import dev.idefix.app.ui.theme.Small
import dev.idefix.app.ui.theme.SmallStrong
import dev.idefix.app.ui.theme.Strong
import dev.idefix.app.ui.theme.poster
import dev.idefix.app.util.Frontmatter
import kotlinx.coroutines.flow.drop

private val externalLink = Regex("^(https?|mailto|tel):.*", RegexOption.IGNORE_CASE)
private val ReadingWidth = 720.dp

@Composable
fun MarkdownPreview(
    document: MarkdownDocument,
    onInternalLink: (String) -> Unit,
    initialScroll: ScrollPosition = ScrollPosition(),
    onScrollChanged: (ScrollPosition) -> Unit = {},
) {
    val palette = LocalPalette.current
    val list = rememberLazyListState(initialScroll.item, initialScroll.offset)
    LaunchedEffect(list) {
        snapshotFlow { ScrollPosition(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) }
            .drop(1)
            .collect(onScrollChanged)
    }
    CompositionLocalProvider(LocalUriHandler provides rememberLinkHandler(onInternalLink)) {
        Markdown(
            document.markdown,
            colors = markdownColor(
                text = palette.foreground,
                codeBackground = palette.popover,
                inlineCodeBackground = palette.popover,
                dividerColor = palette.border,
                tableBackground = palette.popover,
            ),
            typography = typography(),
            padding = markdownPadding(block = 5.dp),
            modifier = Modifier.fillMaxSize().wrapContentWidth().widthIn(max = ReadingWidth),
            success = { markdown, components, modifier ->
                LazyColumn(modifier, list, PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
                    document.frontmatter?.takeIf { it.fields.isNotEmpty() }?.let { item { FrontmatterCard(it) } }
                    items(markdown.node.children, contentType = { it.type }) {
                        MarkdownElement(it, components, markdown.content)
                    }
                }
            },
        )
    }
}

@Composable
private fun rememberLinkHandler(onInternalLink: (String) -> Unit): UriHandler {
    val platform = LocalUriHandler.current
    val openInternal by rememberUpdatedState(onInternalLink)
    return remember(platform) {
        object : UriHandler {
            override fun openUri(uri: String) {
                if (externalLink.matches(uri)) runCatching { platform.openUri(uri) } else openInternal(uri)
            }
        }
    }
}

@Composable
private fun typography() = Body.copy(lineHeight = 26.sp).let { text ->
    markdownTypography(
        h1 = poster(38.sp),
        h2 = poster(31.sp),
        h3 = poster(26.sp),
        h4 = Strong.copy(fontSize = 18.sp),
        h5 = Strong,
        h6 = SmallStrong,
        text = text,
        textLink = TextLinkStyles(SpanStyle(LocalPalette.current.tint, fontWeight = FontWeight.SemiBold)),
        paragraph = text,
        ordered = text,
        bullet = text,
        list = text,
        quote = text.copy(fontStyle = FontStyle.Italic, color = LocalPalette.current.muted),
        code = Mono.copy(fontSize = 13.sp, lineHeight = 20.sp),
        inlineCode = Mono.copy(fontSize = 13.sp),
        table = Small,
        alertTitle = SmallStrong,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrontmatterCard(frontmatter: Frontmatter) {
    val palette = LocalPalette.current
    var expanded by remember { mutableStateOf(true) }
    val details = frontmatter.fields.filterNot { it.isTags }
    Column(
        Modifier.padding(bottom = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.popover)
            .clickable { expanded = !expanded }.padding(16.dp, 12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Frontmatter", Modifier.weight(1f), style = SmallStrong)
            Icon(
                if (expanded) Lucide.ChevronUp else Lucide.ChevronDown,
                if (expanded) "Collapse frontmatter" else "Expand frontmatter",
                Modifier.size(18.dp),
                palette.muted,
            )
        }
        if (frontmatter.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                frontmatter.tags.forEach { tag ->
                    Text(tag, Modifier.background(palette.tile, CircleShape).padding(10.dp, 4.dp), style = Label)
                }
            }
        }
        if (expanded) {
            details.forEach { field ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        field.key,
                        Modifier.weight(1f),
                        palette.muted,
                        style = Small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        field.displayValue,
                        Modifier.weight(2f),
                        style = Small,
                        maxLines = if (field.isLongValue) 1 else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
