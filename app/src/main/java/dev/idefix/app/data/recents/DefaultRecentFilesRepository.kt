package dev.idefix.app.data.recents

import dev.idefix.app.data.database.RecentDao
import dev.idefix.app.data.database.RecentFileEntity
import dev.idefix.app.domain.model.RecentFile
import dev.idefix.app.domain.repository.ReadingPosition
import dev.idefix.app.domain.repository.RecentFilesRepository
import dev.idefix.app.domain.repository.ScrollPosition
import kotlinx.coroutines.flow.Flow

private const val HISTORY_LIMIT = 50

class DefaultRecentFilesRepository(private val recentDao: RecentDao) : RecentFilesRepository {

    override val recentFiles: Flow<List<RecentFile>> = recentDao.observe()

    override suspend fun recordOpen(fileId: Long): ReadingPosition {
        val now = System.currentTimeMillis()
        val opened = recentDao.get(fileId)?.copy(openedAt = now) ?: RecentFileEntity(fileId, now)
        recentDao.upsert(opened)
        recentDao.trim(HISTORY_LIMIT)
        return ReadingPosition(opened.cursorOffset, ScrollPosition(opened.scrollItem, opened.scrollOffset))
    }

    override suspend fun updatePosition(fileId: Long, position: ReadingPosition) =
        recentDao.updatePosition(fileId, position.cursorOffset, position.scroll.item, position.scroll.offset)

    override suspend fun clearHistory() = recentDao.clear()
}
