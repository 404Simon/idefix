package dev.idefix.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import dev.idefix.app.domain.model.ThemeMode
import kotlin.math.cos
import kotlin.math.sin

private const val MATCHA_HUE = 172f

@Immutable
data class Palette(
    val background: Color,
    val foreground: Color,
    val muted: Color,
    val popover: Color,
    val border: Color,
    val frame: Color,
    val tile: Color,
    val primary: Color,
    val onPrimary: Color,
    val tint: Color,
    val danger: Color,
)

private fun oklch(lightness: Float, chroma: Float, hue: Float): Color {
    val radians = Math.toRadians(hue.toDouble())
    val a = chroma * cos(radians).toFloat()
    val b = chroma * sin(radians).toFloat()
    return Color(lightness, a, b, colorSpace = ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

private fun palette(dark: Boolean, hue: Float) = if (dark) {
    Palette(
        background = Color.Black,
        foreground = oklch(0.94f, 0.015f, hue),
        muted = oklch(0.73f, 0.025f, hue),
        popover = oklch(0.21f, 0.016f, hue),
        border = oklch(0.32f, 0.022f, hue),
        frame = oklch(0.18f, 0.014f, hue),
        tile = oklch(0.34f, 0.062f, hue),
        primary = oklch(0.76f, 0.135f, hue),
        onPrimary = oklch(0.17f, 0.03f, hue),
        tint = oklch(0.76f, 0.135f, hue),
        danger = oklch(0.72f, 0.17f, 27f),
    )
} else {
    Palette(
        background = oklch(0.985f, 0.006f, hue),
        foreground = oklch(0.22f, 0.025f, hue),
        muted = oklch(0.47f, 0.03f, hue),
        popover = oklch(0.995f, 0.003f, hue),
        border = oklch(0.88f, 0.018f, hue),
        frame = oklch(0.94f, 0.016f, hue),
        tile = oklch(0.88f, 0.06f, hue),
        primary = oklch(0.42f, 0.085f, hue),
        onPrimary = oklch(0.98f, 0.01f, hue),
        tint = oklch(0.46f, 0.09f, hue),
        danger = oklch(0.52f, 0.2f, 27f),
    )
}

private val LocalDark = staticCompositionLocalOf { true }
val LocalPalette = compositionLocalOf { palette(dark = true, MATCHA_HUE) }

private val IdefixTypography = Typography().run {
    copy(
        headlineMedium = poster(headlineMedium.fontSize),
        headlineSmall = poster(headlineSmall.fontSize),
        titleLarge = poster(titleLarge.fontSize),
        titleMedium = Strong,
        titleSmall = SmallStrong,
        bodyLarge = Body,
        bodyMedium = Small,
        bodySmall = Label,
        labelLarge = SmallStrong,
        labelMedium = Label,
        labelSmall = Label,
    )
}

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun IdefixTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val palette = remember(dark) { palette(dark, MATCHA_HUE) }
    val scheme = remember(palette) {
        (if (dark) darkColorScheme() else lightColorScheme()).copy(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.tile,
            onPrimaryContainer = palette.foreground,
            secondaryContainer = palette.tile,
            onSecondaryContainer = palette.foreground,
            tertiaryContainer = palette.tile,
            onTertiaryContainer = palette.foreground,
            background = palette.background,
            onBackground = palette.foreground,
            surface = palette.background,
            onSurface = palette.foreground,
            onSurfaceVariant = palette.muted,
            surfaceContainerLow = palette.popover,
            surfaceContainer = palette.popover,
            surfaceContainerHigh = palette.popover,
            surfaceContainerHighest = palette.border,
            outline = palette.muted,
            outlineVariant = palette.border,
            inverseSurface = palette.foreground,
            inverseOnSurface = palette.background,
            error = palette.danger,
        )
    }
    MaterialTheme(scheme, typography = IdefixTypography) {
        CompositionLocalProvider(LocalDark provides dark, LocalTextStyle provides Body) {
            ProvidePalette(palette, content)
        }
    }
}

@Composable
fun Toned(name: String, content: @Composable () -> Unit) {
    val dark = LocalDark.current
    val palette = remember(name, dark) { palette(dark, hue = name.lowercase().hashCode().mod(360).toFloat()) }
    ProvidePalette(palette, content)
}

@Composable
private fun ProvidePalette(palette: Palette, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalPalette provides palette,
    LocalContentColor provides palette.foreground,
    content = content,
)
