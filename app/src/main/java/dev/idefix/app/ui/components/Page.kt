package dev.idefix.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Small
import dev.idefix.app.ui.theme.poster

val Gutter = 16.dp
private val BarHeight = 56.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    meta: String? = null,
    onBack: (() -> Unit)? = null,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    columns: GridCells = GridCells.Fixed(1),
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyGridScope.() -> Unit,
) {
    val grid = rememberLazyGridState()
    val density = LocalDensity.current
    val collapsed by remember(grid) {
        derivedStateOf {
            val scrolled = with(density) { grid.firstVisibleItemScrollOffset.toDp() }
            if (grid.firstVisibleItemIndex > 0) 1f else ((scrolled - 40.dp) / 40.dp).coerceIn(0f, 1f)
        }
    }
    val list = @Composable {
        LazyVerticalGrid(
            columns,
            Modifier.fillMaxSize().statusBarsPadding().padding(top = BarHeight),
            grid,
            PaddingValues(start = Gutter, end = Gutter, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            wide { PageTitle(title, meta) }
            content()
        }
    }
    Box(modifier.fillMaxSize().background(LocalPalette.current.background)) {
        if (onRefresh == null) list() else PullToRefreshBox(refreshing, onRefresh) { list() }
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(BarHeight).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onBack?.let { IconAction(Lucide.ArrowLeft, "Back", it) }
            Line(
                title,
                Modifier.weight(1f).padding(horizontal = 8.dp).graphicsLayer { alpha = collapsed },
                style = poster(26.sp),
            )
            actions()
        }
    }
}

@Composable
fun PageTitle(title: String, meta: String?, modifier: Modifier = Modifier) = Column(modifier.padding(bottom = 16.dp)) {
    Text(title, style = poster(if (title.length <= 18) 48.sp else 36.sp))
    meta?.let { Text(it, color = LocalPalette.current.muted, style = Small) }
}

fun LazyGridScope.wide(key: Any? = null, content: @Composable LazyGridItemScope.() -> Unit) =
    item(key, { GridItemSpan(maxLineSpan) }, content = content)

fun Modifier.bleed(amount: Dp) = layout { measurable, constraints ->
    val extra = amount.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) =
    Text(title, modifier.padding(top = 20.dp, bottom = 8.dp), style = poster(28.sp))

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) = Column(
    modifier.fillMaxWidth().padding(24.dp, 48.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterHorizontally,
) {
    Icon(icon, null, Modifier.size(40.dp), LocalPalette.current.tint)
    Text(title, Modifier.padding(top = 8.dp), style = poster(30.sp), textAlign = TextAlign.Center)
    Text(description, color = LocalPalette.current.muted, style = Small, textAlign = TextAlign.Center)
    Box(Modifier.padding(top = 8.dp)) { action() }
}

@Composable
fun ErrorState(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) =
    EmptyState(Lucide.CircleAlert, "Something went wrong", message, modifier) {
        onRetry?.let { Pill("Try again", it) }
    }

@Composable
fun LoadingState(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { Spinner() }

@Composable
fun Tile(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    meta: @Composable () -> Unit = {},
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.padding(bottom = 10.dp).pressable(shape, enabled, onClick)
            .fillMaxWidth().height(80.dp).background(palette.tile)
            .border(2.dp, if (selected) palette.primary else Color.Transparent, shape)
            .padding(horizontal = 14.dp),
        Arrangement.Center,
    ) {
        Text(title, style = poster(26.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        meta()
    }
}

@Composable
fun ListRow(
    title: @Composable () -> Unit,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    trailing: String? = null,
    detail: @Composable () -> Unit = {},
) {
    val palette = LocalPalette.current
    Row(
        modifier.fillMaxWidth().pressable(RoundedCornerShape(14.dp), onClick = onClick)
            .background(if (selected) palette.tint.copy(alpha = 0.14f) else palette.background)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).background(palette.tile, RoundedCornerShape(12.dp)), Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), palette.foreground)
        }
        Column(Modifier.weight(1f)) {
            title()
            Line(subtitle, color = palette.muted, style = Small)
            detail()
        }
        trailing?.let { Text(it, color = palette.muted, style = Small, maxLines = 1) }
    }
}
