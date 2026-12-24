package dev.idefix.app.ui.components

import android.text.format.DateUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import dev.idefix.app.domain.model.SNIPPET_HIGHLIGHT_END
import dev.idefix.app.domain.model.SNIPPET_HIGHLIGHT_START

private val whitespace = Regex("\\s+")

fun relativeTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    if (now - timestamp in 0 until DateUtils.MINUTE_IN_MILLIS) return "just now"
    return DateUtils.getRelativeTimeSpanString(
        timestamp,
        now,
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

fun count(amount: Int, noun: String): String = if (amount == 1) "1 $noun" else "$amount ${noun}s"

fun facts(vararg facts: String?): String = facts.filterNot { it.isNullOrEmpty() }.joinToString(" · ")

fun highlightMarkers(snippet: String, color: Color): AnnotatedString = buildAnnotatedString {
    val parts = snippet.trim().replace(whitespace, " ").split(SNIPPET_HIGHLIGHT_START)
    append(parts.first())
    for (part in parts.drop(1)) {
        withStyle(highlight(color)) { append(part.substringBefore(SNIPPET_HIGHLIGHT_END)) }
        append(part.substringAfter(SNIPPET_HIGHLIGHT_END, ""))
    }
}

fun highlightTerms(text: String, query: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    for (term in query.split(whitespace).filter { it.length > 1 }) {
        var index = text.indexOf(term, ignoreCase = true)
        while (index >= 0) {
            addStyle(highlight(color), index, index + term.length)
            index = text.indexOf(term, index + term.length, ignoreCase = true)
        }
    }
}

private fun highlight(color: Color) = SpanStyle(color, fontWeight = FontWeight.SemiBold)
