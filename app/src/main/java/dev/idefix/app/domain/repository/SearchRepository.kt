package dev.idefix.app.domain.repository

import dev.idefix.app.domain.model.IndexedNote
import dev.idefix.app.domain.model.SearchMode
import dev.idefix.app.domain.model.SearchOutcome

interface SearchRepository {
    suspend fun search(
        query: String,
        mode: SearchMode,
        caseSensitive: Boolean = false,
        prefixOnly: Boolean = false,
    ): SearchOutcome

    suspend fun notes(): List<IndexedNote>
}
