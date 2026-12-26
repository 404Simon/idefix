package dev.idefix.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.idefix.app.ui.theme.LocalPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

val LocalWide = compositionLocalOf { false }
private val FrameShape = RoundedCornerShape(20.dp)
private val ListPaneWidth = 340.dp

@Composable
fun ListDetail(
    detailOpen: Boolean,
    onBack: () -> Unit,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    backClosesDetail: Boolean = true,
) {
    val saved = rememberSaveableStateHolder()
    val pane = @Composable { isDetail: Boolean ->
        saved.SaveableStateProvider(isDetail) { if (isDetail) detail() else list() }
    }
    if (LocalWide.current) {
        BackHandler(detailOpen, onBack)
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
            Frame(Modifier.width(ListPaneWidth)) { pane(false) }
            Frame(Modifier.weight(1f)) { pane(true) }
        }
    } else {
        SlidingPanes(detailOpen, onBack, backClosesDetail, pane)
    }
}

@Composable
fun <T : Any> rememberDetail(value: T?): T? {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    return if (LocalWide.current) value else last
}

@Composable
fun Frame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = if (LocalWide.current) FrameShape else RectangleShape
    Box(modifier.fillMaxHeight().clip(shape).background(LocalPalette.current.background)) { content() }
}

@Composable
private fun SlidingPanes(
    detailOpen: Boolean,
    onBack: () -> Unit,
    backClosesDetail: Boolean,
    pane: @Composable (Boolean) -> Unit,
) {
    val state = remember { SeekableTransitionState(detailOpen) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(detailOpen) { state.animateTo(detailOpen) }
    BackHandler(detailOpen && !backClosesDetail, onBack)
    PredictiveBackHandler(detailOpen && backClosesDetail) { progress ->
        try {
            progress.collect { state.seekTo(it.progress, targetState = false) }
            onBack()
        } catch (e: CancellationException) {
            scope.launch { state.animateTo(true) }
            throw e
        }
    }
    rememberTransition(state, label = "panes").AnimatedContent(
        Modifier.fillMaxSize(),
        transitionSpec = {
            val back = !targetState
            (pushEnter(back) togetherWith pushExit(back)).apply { targetContentZIndex = if (back) 0f else 1f } using null
        },
    ) { pane(it) }
}
