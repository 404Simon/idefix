package dev.idefix.app.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.idefix.app.R

@OptIn(ExperimentalTextApi::class)
private fun variable(resource: Int, weight: FontWeight) =
    Font(resource, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Figtree = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
        .map { variable(R.font.figtree, it) },
)
private val Sofia = FontFamily(variable(R.font.sofiasansextracondensed, FontWeight.ExtraBold))

val Body = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 1.4.em)
val Small = Body.copy(fontSize = 14.sp)
val Strong = Body.copy(fontWeight = FontWeight.SemiBold)
val SmallStrong = Small.copy(fontWeight = FontWeight.SemiBold)
val Label = SmallStrong.copy(fontSize = 12.sp)
val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 22.sp)

fun poster(size: TextUnit) = TextStyle(
    fontFamily = Sofia,
    fontWeight = FontWeight.ExtraBold,
    fontSize = size,
    lineHeight = 0.96.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)
