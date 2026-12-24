package dev.idefix.app.domain.model

interface NoteRef {
    val uri: String
    val relativePath: String
    val filename: String get() = relativePath.substringAfterLast('/')
    val folder: String get() = relativePath.substringBeforeLast('/', "")
}

data class VaultFile(
    override val uri: String,
    override val relativePath: String,
    val lastModified: Long? = null,
    val size: Long? = null,
) : NoteRef

data class IndexedNote(
    val fileId: Long,
    override val uri: String,
    override val relativePath: String,
    val lastModified: Long? = null,
) : NoteRef

data class RecentFile(
    val fileId: Long,
    override val uri: String,
    override val relativePath: String,
    val openedAt: Long,
    val cursorOffset: Int = 0,
    val scrollOffset: Int = 0,
) : NoteRef

enum class DocumentMode { PREVIEW, SOURCE }
