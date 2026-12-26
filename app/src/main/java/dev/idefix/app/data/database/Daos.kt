package dev.idefix.app.data.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.SkipQueryVerification
import androidx.room.Upsert
import dev.idefix.app.domain.model.IndexSummary
import dev.idefix.app.domain.model.RecentFile
import kotlinx.coroutines.flow.Flow

@Dao
interface FileDao {
    @Query("SELECT * FROM files ORDER BY relative_path COLLATE NOCASE")
    suspend fun getAll(): List<FileEntity>

    @Query("SELECT * FROM files WHERE document_uri = :uri OR relative_path = :path ORDER BY document_uri = :uri DESC LIMIT 1")
    suspend fun find(uri: String, path: String): FileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(file: FileEntity): Long

    @Query("DELETE FROM files WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM files")
    suspend fun deleteAll()

    @Query(
        """SELECT COUNT(*) AS fileCount, MAX(last_indexed_at) AS lastIndexedAt,
                  COUNT(CASE WHEN index_status = 'ERROR' THEN 1 END) AS failedCount
           FROM files""",
    )
    suspend fun summary(): IndexSummary
}

data class FtsHit(@Embedded val file: FileEntity, val snippet: String)

data class IndexedContent(@Embedded val file: FileEntity, val content: String)

@Dao
interface FtsDao {
    @SkipQueryVerification
    @Query("INSERT INTO file_fts(rowid, filename, path, content) VALUES (:fileId, :filename, :path, :content)")
    suspend fun insert(fileId: Long, filename: String, path: String, content: String)

    @SkipQueryVerification
    @Query("DELETE FROM file_fts WHERE rowid = :fileId")
    suspend fun delete(fileId: Long)

    @SkipQueryVerification
    @Query("DELETE FROM file_fts")
    suspend fun deleteAll()

    @SkipQueryVerification
    @Query(
        """SELECT files.*, snippet(file_fts, 2, char(1), char(2), '…', 18) AS snippet
           FROM file_fts JOIN files ON files.id = file_fts.rowid
           WHERE file_fts MATCH :matchQuery
           ORDER BY rank
           LIMIT :limit""",
    )
    suspend fun search(matchQuery: String, limit: Int): List<FtsHit>

    @SkipQueryVerification
    @Query("SELECT content FROM file_fts WHERE rowid = :fileId")
    suspend fun contentFor(fileId: Long): String?

    @SkipQueryVerification
    @Query(
        """SELECT files.*, file_fts.content AS content
           FROM files JOIN file_fts ON file_fts.rowid = files.id
           WHERE files.id > :afterId
           ORDER BY files.id
           LIMIT :limit""",
    )
    suspend fun contentPage(afterId: Long, limit: Int): List<IndexedContent>

    @SkipQueryVerification
    @Query("SELECT COUNT(*) FROM file_fts")
    suspend fun count(): Int
}

@Dao
interface RecentDao {
    @Query(
        """SELECT files.id AS fileId, files.document_uri AS uri, files.relative_path AS relativePath,
                  opened_at AS openedAt
           FROM recent_files JOIN files ON files.id = file_id
           ORDER BY opened_at DESC""",
    )
    fun observe(): Flow<List<RecentFile>>

    @Query("SELECT * FROM recent_files WHERE file_id = :fileId")
    suspend fun get(fileId: Long): RecentFileEntity?

    @Upsert
    suspend fun upsert(file: RecentFileEntity)

    @Query(
        """UPDATE recent_files
           SET cursor_offset = :cursorOffset, scroll_item = :scrollItem, scroll_offset = :scrollOffset
           WHERE file_id = :fileId""",
    )
    suspend fun updatePosition(fileId: Long, cursorOffset: Int, scrollItem: Int, scrollOffset: Int)

    @Query("DELETE FROM recent_files")
    suspend fun clear()

    @Query("DELETE FROM recent_files WHERE file_id NOT IN (SELECT file_id FROM recent_files ORDER BY opened_at DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("DELETE FROM recent_files WHERE file_id NOT IN (SELECT id FROM files)")
    suspend fun removeOrphans()
}
