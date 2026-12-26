package dev.idefix.app.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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

private const val FADE_MS = 140
private const val PARALLAX = 4
private const val PRESSED_SCALE = 0.96f

fun <T> gentle() = spring<T>(dampingRatio = 1f, stiffness = 420f)
fun <T> lively() = spring<T>(dampingRatio = 0.72f, stiffness = 520f)
private val PageSpring = spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = IntOffset(1, 1))

val FadeIn: EnterTransition = fadeIn(tween(FADE_MS))
val FadeOut: ExitTransition = fadeOut(tween(FADE_MS))

fun pushEnter(back: Boolean): EnterTransition =
    slideInHorizontally(PageSpring) { if (back) -it / PARALLAX else it }

fun pushExit(back: Boolean): ExitTransition =
    slideOutHorizontally(PageSpring) { if (back) it else -it / PARALLAX }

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
