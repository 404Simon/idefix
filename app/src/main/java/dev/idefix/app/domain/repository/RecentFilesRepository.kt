package dev.idefix.app.domain.repository

import dev.idefix.app.domain.model.RecentFile
import kotlinx.coroutines.flow.Flow

data class ReadingPosition(val cursorOffset: Int = 0, val scrollOffset: Int = 0)

interface RecentFilesRepository {
    val recentFiles: Flow<List<RecentFile>>

    suspend fun recordOpen(fileId: Long): ReadingPosition

    suspend fun updatePosition(fileId: Long, position: ReadingPosition)

    suspend fun clearHistory()
}
