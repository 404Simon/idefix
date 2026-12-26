package dev.idefix.app.domain.repository

import dev.idefix.app.domain.model.RecentFile
import kotlinx.coroutines.flow.Flow

data class ScrollPosition(val item: Int = 0, val offset: Int = 0)

data class ReadingPosition(val cursorOffset: Int = 0, val scroll: ScrollPosition = ScrollPosition())

interface RecentFilesRepository {
    val recentFiles: Flow<List<RecentFile>>

    suspend fun recordOpen(fileId: Long): ReadingPosition

    suspend fun updatePosition(fileId: Long, position: ReadingPosition)

    suspend fun clearHistory()
}
