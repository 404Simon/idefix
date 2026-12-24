package dev.idefix.app.util

object MarkdownLines {

    data class LineRange(
        val number: Int,
        val start: Int,
        val contentEnd: Int,
        val end: Int,
        val text: String,
    )

    fun split(text: String): List<LineRange> {
        if (text.isEmpty()) return emptyList()
        val result = ArrayList<LineRange>(text.count { it == '\n' } + 1)
        var start = 0
        var number = 1
        var index = 0
        while (index < text.length) {
            if (text[index] == '\n') {
                val contentEnd = if (index > start && text[index - 1] == '\r') index - 1 else index
                result += LineRange(number, start, contentEnd, index + 1, text.substring(start, contentEnd))
                start = index + 1
                number++
            }
            index++
        }
        if (start < text.length) {
            val contentEnd = if (text.endsWith("\r")) text.length - 1 else text.length
            result += LineRange(number, start, contentEnd, text.length, text.substring(start, contentEnd))
        }
        return result
    }

    fun lineCount(text: String): Int = text.count { it == '\n' } + if (text.endsWith('\n')) 0 else 1

    fun offsetForLine(text: String, lineNumber: Int): Int {
        var offset = 0
        repeat(lineNumber - 1) {
            offset = text.indexOf('\n', offset) + 1
            if (offset == 0) return text.length
        }
        return offset
    }

    fun lineNumberForOffset(text: String, offset: Int): Int =
        (0 until offset.coerceIn(0, text.length)).count { text[it] == '\n' } + 1

    fun detectNewline(text: String): String = if (text.contains("\r\n")) "\r\n" else "\n"

    fun findLine(text: String, needle: String, ignoreCase: Boolean = true): Int? {
        if (needle.isEmpty()) return null
        val index = text.indexOf(needle, ignoreCase = ignoreCase)
        return if (index < 0) null else lineNumberForOffset(text, index)
    }
}
