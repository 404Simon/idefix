package dev.idefix.app.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.idefix.app.domain.model.NoteRef

enum class IndexStatus { OK, ERROR }

@Entity(
    tableName = "files",
    indices = [
        Index(value = ["relative_path"], unique = true),
        Index(value = ["document_uri"]),
    ],
)
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "document_uri") override val uri: String,
    @ColumnInfo(name = "relative_path") override val relativePath: String,
    @ColumnInfo(name = "last_modified") val lastModified: Long?,
    val size: Long?,
    val fingerprint: String,
    @ColumnInfo(name = "index_status") val status: IndexStatus = IndexStatus.OK,
    @ColumnInfo(name = "last_indexed_at") val lastIndexedAt: Long = System.currentTimeMillis(),
) : NoteRef

@Entity(tableName = "recent_files")
data class RecentFileEntity(
    @PrimaryKey @ColumnInfo(name = "file_id") val fileId: Long,
    @ColumnInfo(name = "opened_at") val openedAt: Long,
    @ColumnInfo(name = "cursor_offset") val cursorOffset: Int = 0,
    @ColumnInfo(name = "scroll_item", defaultValue = "0") val scrollItem: Int = 0,
    @ColumnInfo(name = "scroll_offset") val scrollOffset: Int = 0,
)
