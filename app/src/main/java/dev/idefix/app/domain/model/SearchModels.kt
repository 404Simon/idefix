package dev.idefix.app.domain.model

enum class SearchMode(val label: String) {
    FILENAME("Filename"),
    TEXT("Full text"),
    LITERAL("Exact"),
    REGEX("Regex"),
}

enum class SearchCommand(
    val key: Char,
    val label: String,
    val mode: SearchMode? = null,
) {
    FILENAME('f', "Filename", SearchMode.FILENAME),
    GREP('g', "Grep", SearchMode.TEXT),
    NEW_NOTE('n', "New note"),
    MODUL('m', "Modul_"),
    ;

    companion object {
        fun fromKey(key: Char): SearchCommand? = entries.firstOrNull { it.key == key.lowercaseChar() }
    }
}

const val MODUL_PREFIX = "Modul_"

const val SNIPPET_HIGHLIGHT_START = '\u0001'
const val SNIPPET_HIGHLIGHT_END = '\u0002'

data class SearchResult(
    val fileId: Long,
    override val uri: String,
    override val relativePath: String,
    val line: Int? = null,
    val snippet: String? = null,
    val lastModified: Long? = null,
) : NoteRef

data class SearchOutcome(
    val results: List<SearchResult> = emptyList(),
    val error: String? = null,
    val durationMs: Long = 0,
)
