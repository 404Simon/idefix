package dev.idefix.app

import android.content.Context
import dev.idefix.app.data.database.IdefixDatabase
import dev.idefix.app.data.index.DefaultIndexRepository
import dev.idefix.app.data.lectures.SafLectureRepository
import dev.idefix.app.data.recents.DefaultRecentFilesRepository
import dev.idefix.app.data.search.DefaultSearchRepository
import dev.idefix.app.data.settings.DataStoreSettingsRepository
import dev.idefix.app.data.tasks.DefaultTodoRepository
import dev.idefix.app.data.vault.SafVaultRepository
import dev.idefix.app.domain.repository.IndexRepository
import dev.idefix.app.domain.repository.LectureRepository
import dev.idefix.app.domain.repository.RecentFilesRepository
import dev.idefix.app.domain.repository.SearchRepository
import dev.idefix.app.domain.repository.SettingsRepository
import dev.idefix.app.domain.repository.TodoRepository
import dev.idefix.app.domain.repository.VaultRepository
import dev.idefix.app.sync.SyncCoordinator

class AppContainer(context: Context) {
    private val database = IdefixDatabase.build(context)
    val settings: SettingsRepository = DataStoreSettingsRepository(context)
    val messages = Messages()
    val sync = SyncCoordinator()
    val vault: VaultRepository = SafVaultRepository(context)
    val lectures: LectureRepository = SafLectureRepository(context)
    val index: IndexRepository = DefaultIndexRepository(database, vault, sync)
    val search: SearchRepository = DefaultSearchRepository(database.fileDao(), database.ftsDao(), index)
    val todos: TodoRepository = DefaultTodoRepository(search, database.ftsDao(), vault, index)
    val recents: RecentFilesRepository = DefaultRecentFilesRepository(database.recentDao())
}
