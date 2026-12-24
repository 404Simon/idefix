package dev.idefix.app.domain.repository

import dev.idefix.app.domain.model.IndexResult
import dev.idefix.app.domain.model.IndexState
import dev.idefix.app.domain.model.IndexSummary
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.VaultFile
import kotlinx.coroutines.flow.StateFlow

interface IndexRepository {
    val state: StateFlow<IndexState>

    val revision: StateFlow<Long>

    suspend fun rebuild(includeHidden: Boolean): IndexResult

    suspend fun reconcile(includeHidden: Boolean): IndexResult

    suspend fun reindex(note: NoteRef): Long

    suspend fun move(fileId: Long, target: VaultFile)

    suspend fun remove(fileId: Long)

    suspend fun clear()

    suspend fun fileId(note: NoteRef): Long?

    suspend fun summary(): IndexSummary

    fun cancel()
}
