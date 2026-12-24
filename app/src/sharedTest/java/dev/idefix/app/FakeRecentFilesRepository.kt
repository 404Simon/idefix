package dev.idefix.app

import dev.idefix.app.domain.model.RecentFile
import dev.idefix.app.domain.repository.ReadingPosition
import dev.idefix.app.domain.repository.RecentFilesRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeRecentFilesRepository : RecentFilesRepository {
    override val recentFiles = MutableStateFlow<List<RecentFile>>(emptyList())

    override suspend fun recordOpen(fileId: Long) = ReadingPosition()

    override suspend fun updatePosition(fileId: Long, position: ReadingPosition) = Unit

    override suspend fun clearHistory() = Unit
}
