package dev.idefix.app.ui.components

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset

private const val FADE_OUT_MS = 90
private const val FADE_IN_MS = 180
private const val PARALLAX = 4
private const val PRESSED_SCALE = 0.96f

fun <T> gentle() = spring<T>(dampingRatio = 1f, stiffness = 420f)
fun <T> lively() = spring<T>(dampingRatio = 0.72f, stiffness = 520f)
private val PageSpring = spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = IntOffset(1, 1))

val TabEnter: EnterTransition =
    fadeIn(tween(FADE_IN_MS, FADE_OUT_MS)) + scaleIn(tween(FADE_IN_MS, FADE_OUT_MS), initialScale = 0.98f)
val TabExit: ExitTransition = fadeOut(tween(FADE_OUT_MS))

fun pushEnter(back: Boolean): EnterTransition =
    slideInHorizontally(PageSpring) { if (back) -it / PARALLAX else it }

fun pushExit(back: Boolean): ExitTransition =
    slideOutHorizontally(PageSpring) { if (back) it else -it / PARALLAX }

fun <T> AnimatedContentTransitionScope<T>.swap(): ContentTransform =
    (fadeIn(gentle()) + scaleIn(lively(), 0.8f)) togetherWith (fadeOut(gentle()) + scaleOut(gentle(), 0.8f)) using null

@Composable
fun Modifier.pressable(shape: Shape, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) PRESSED_SCALE else 1f, lively(), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clip(shape).clickable(interactions, ripple(), enabled, role = Role.Button, onClick = onClick)
}
