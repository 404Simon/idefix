package dev.idefix.app.ui.lectures

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.File
import com.composables.icons.lucide.FileArchive
import com.composables.icons.lucide.FileCode
import com.composables.icons.lucide.FileImage
import com.composables.icons.lucide.FileMusic
import com.composables.icons.lucide.FilePlay
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SearchX
import dev.idefix.app.domain.model.LectureEntry
import dev.idefix.app.domain.model.LectureEntryKind
import dev.idefix.app.ui.components.ButtonStyle
import dev.idefix.app.ui.components.EmptyState
import dev.idefix.app.ui.components.ErrorState
import dev.idefix.app.ui.components.IconAction
import dev.idefix.app.ui.components.Line
import dev.idefix.app.ui.components.ListDetail
import dev.idefix.app.ui.components.ListRow
import dev.idefix.app.ui.components.LoadingState
import dev.idefix.app.ui.components.LocalWide
import dev.idefix.app.ui.components.Page
import dev.idefix.app.ui.components.Pill
import dev.idefix.app.ui.components.SearchField
import dev.idefix.app.ui.components.bleed
import dev.idefix.app.ui.components.count
import dev.idefix.app.ui.components.facts
import dev.idefix.app.ui.components.pressable
import dev.idefix.app.ui.components.relativeTime
import dev.idefix.app.ui.components.rememberDetail
import dev.idefix.app.ui.components.wide
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Mono
import dev.idefix.app.ui.theme.Toned
import dev.idefix.app.ui.theme.poster
import dev.idefix.app.util.MarkdownLines

private const val FILTER_THRESHOLD = 8

@Composable
fun LecturesScreen(
    state: LecturesUiState,
    viewModel: LecturesViewModel,
    configured: Boolean,
    available: Boolean,
    onChooseFolder: () -> Unit,
    onMessage: (String) -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val context = LocalContext.current
    val openExternally = { entry: LectureEntry -> context.view(entry, onMessage) }
    ListDetail(
        detailOpen = state.path.isNotEmpty(),
        onBack = { if (state.viewer == null) viewModel.goBack() else viewModel.closeViewer() },
        backClosesDetail = state.path.size == 1 && state.viewer == null,
        list = {
            Page(
                "Lectures",
                meta = if (available) count(state.lectures.size, "lecture") else null,
                refreshing = state.isLoading && state.lectures.isNotEmpty(),
                onRefresh = viewModel::refresh,
                columns = GridCells.Adaptive(150.dp),
                actions = actions,
            ) {
                when {
                    !available -> wide { FolderPrompt(configured, onChooseFolder) }
                    state.lectures.isNotEmpty() -> items(state.lectures, key = { it.uri }) { lecture ->
                        val selected = LocalWide.current && lecture.uri == state.path.firstOrNull()?.uri
                        LectureTile(lecture, selected, Modifier.animateItem()) { viewModel.openLecture(lecture) }
                    }
                    state.isLoading -> wide { LoadingState() }
                    state.error != null -> wide { ErrorState(state.error, onRetry = viewModel::refresh) }
                    else -> wide {
                        EmptyState(Lucide.GraduationCap, "No lectures", "Every subfolder of the lectures folder is one lecture.")
                    }
                }
            }
        },
        detail = {
            val path = rememberDetail(state.path.takeIf { it.isNotEmpty() })
            if (path == null) {
                EmptyState(Lucide.GraduationCap, "Select a lecture", "Its folders and files open here.")
            } else {
                Toned(path.first().name) {
                    if (state.viewer != null) {
                        TextViewer(state.viewer, viewModel::closeViewer, { viewModel.openText(state.viewer.entry) }) {
                            openExternally(state.viewer.entry)
                        }
                    } else {
                        FolderPage(path, state, viewModel, openExternally)
                    }
                }
            }
        },
    )
}

@Composable
private fun FolderPrompt(configured: Boolean, onChooseFolder: () -> Unit) = EmptyState(
    Lucide.GraduationCap,
    if (configured) "Folder unavailable" else "Set up lectures",
    if (configured) {
        "Android no longer grants access to the lectures folder. Select it again."
    } else {
        "Select the folder with your lecture material. Every subfolder becomes a lecture."
    },
) { Pill("Choose folder", onChooseFolder, icon = Lucide.FolderOpen) }

@Composable
private fun LectureTile(lecture: LectureEntry, selected: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Toned(lecture.name) {
        val palette = LocalPalette.current
        val shape = RoundedCornerShape(18.dp)
        Box(
            modifier.padding(bottom = 10.dp).pressable(shape, onClick = onClick)
                .fillMaxWidth().height(112.dp).background(palette.tile)
                .border(2.dp, if (selected) palette.primary else Color.Transparent, shape)
                .padding(14.dp),
        ) {
            Text(lecture.name, style = poster(26.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }

@Composable
private fun FolderPage(
    path: List<LectureEntry>,
    state: LecturesUiState,
    viewModel: LecturesViewModel,
    onOpenExternally: (LectureEntry) -> Unit,
) {
    val folder = path.last()
    val context = LocalContext.current
    var filter by remember(folder.uri) { mutableStateOf("") }
    val entries = state.entries.filter { it.name.contains(filter.trim(), ignoreCase = true) }
    Page(
        folder.name,
        meta = if (state.isLoading) null else count(state.entries.size, "item"),
        onBack = if (LocalWide.current && path.size == 1) null else viewModel::goBack,
        refreshing = state.isLoading && state.entries.isNotEmpty(),
        onRefresh = viewModel::refresh,
    ) {
        if (path.size > 1) wide { Breadcrumbs(path, viewModel::openBreadcrumb) }
        if (state.entries.size >= FILTER_THRESHOLD) {
            wide {
                key(folder.uri) {
                    SearchField(
                        filter,
                        "Filter ${folder.name}",
                        {
                            filter = it
                            it
                        },
                        { filter = "" },
                        Modifier.padding(bottom = 10.dp),
                    )
                }
            }
        }
        when {
            state.error != null -> wide { ErrorState(state.error, onRetry = viewModel::refresh) }
            state.isLoading && state.entries.isEmpty() -> wide { LoadingState() }
            state.entries.isEmpty() -> wide { EmptyState(Lucide.FolderOpen, "Empty folder", "There are no files here.") }
            entries.isEmpty() -> wide { EmptyState(Lucide.SearchX, "No matches", "Try a shorter filter.") }
        }
        items(entries, key = { it.uri }) { entry ->
            ListRow(
                title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                subtitle = facts(
                    entry.kind.label,
                    entry.size.takeUnless { entry.isDirectory }?.let { Formatter.formatShortFileSize(context, it) },
                    entry.lastModified?.let(::relativeTime),
                ),
                icon = entry.kind.icon,
                onClick = {
                    when {
                        entry.isDirectory -> viewModel.openFolder(entry)
                        entry.kind.isText -> viewModel.openText(entry)
                        else -> onOpenExternally(entry)
                    }
                },
                modifier = Modifier.bleed(8.dp).animateItem(),
            )
        }
    }
}

@Composable
private fun Breadcrumbs(path: List<LectureEntry>, onClick: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
    Arrangement.spacedBy(4.dp),
    Alignment.CenterVertically,
) {
    path.dropLast(1).forEachIndexed { index, folder ->
        Pill(folder.name, { onClick(index) }, style = ButtonStyle.OUTLINE)
        Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), LocalPalette.current.muted)
    }
    Line(path.last().name)
}

@Composable
private fun TextViewer(viewer: LectureViewer, onBack: () -> Unit, onRetry: () -> Unit, onOpenExternally: () -> Unit) = Page(
    viewer.entry.name,
    meta = viewer.content?.let { facts(viewer.entry.kind.label, count(MarkdownLines.lineCount(it), "line")) },
    onBack = onBack,
    actions = { IconAction(Lucide.ExternalLink, "Open in another app", onOpenExternally) },
) {
    wide {
        when {
            viewer.error != null -> ErrorState(viewer.error, onRetry = onRetry)
            viewer.content == null -> LoadingState()
            else -> SelectionContainer {
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    Text(viewer.content, style = Mono, softWrap = false)
                }
            }
        }
    }
}

private val LectureEntryKind.icon: ImageVector
    get() = when (this) {
        LectureEntryKind.DIRECTORY -> Lucide.Folder
        LectureEntryKind.PDF, LectureEntryKind.TEXT -> Lucide.FileText
        LectureEntryKind.CODE -> Lucide.FileCode
        LectureEntryKind.IMAGE -> Lucide.FileImage
        LectureEntryKind.AUDIO -> Lucide.FileMusic
        LectureEntryKind.VIDEO -> Lucide.FilePlay
        LectureEntryKind.ARCHIVE -> Lucide.FileArchive
        LectureEntryKind.OTHER -> Lucide.File
    }

private fun Context.view(entry: LectureEntry, onMessage: (String) -> Unit) {
    val uri = entry.uri.toUri()
    val type = if (entry.kind == LectureEntryKind.OTHER) entry.mimeType ?: "*/*" else entry.kind.defaultMimeType
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(entry.name, uri)
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onMessage("No app can open ${entry.name}")
    }
}
