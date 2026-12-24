package dev.idefix.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.idefix.app.AppContainer
import dev.idefix.app.domain.model.AppSettings
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.FolderInfo
import dev.idefix.app.domain.model.IndexState
import dev.idefix.app.domain.model.IndexSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface Startup {
    data object Loading : Startup
    data class Welcome(val error: String? = null) : Startup
    data object Ready : Startup
}

data class SyncStatus(
    val index: IndexState = IndexState.Idle,
    val summary: IndexSummary = IndexSummary(),
    val busy: Boolean = false,
)

data class AppUiState(
    val startup: Startup = Startup.Loading,
    val settings: AppSettings = AppSettings(),
    val vault: FolderInfo? = null,
    val lectures: FolderInfo? = null,
    val sync: SyncStatus = SyncStatus(),
)

class AppViewModel(private val app: AppContainer) : ViewModel() {

    private val startup = MutableStateFlow<Startup>(Startup.Loading)

    private val sync = combine(
        app.index.state,
        app.index.revision.map { app.index.summary() },
        app.sync.activeCount,
    ) { index, summary, active -> SyncStatus(index, summary, active > 0) }

    val state: StateFlow<AppUiState> = combine(
        startup,
        app.settings.settings,
        app.vault.vault,
        app.lectures.folder,
        sync,
        ::AppUiState,
    ).stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

    init {
        viewModelScope.launch {
            val settings = app.settings.settings.first()
            settings.lectureUri?.let { uri -> app.messages.attempt { app.lectures.open(uri) } }
            startup.value = settings.vaultUri?.let { restoreVault(it) } ?: Startup.Welcome()
            if (startup.value == Startup.Ready) app.index.reconcile(settings.includeHidden)
        }
    }

    fun selectVault(uri: String) {
        viewModelScope.launch {
            app.index.cancel()
            app.messages.attempt {
                app.vault.open(uri)
                if (app.settings.settings.first().vaultUri != uri) app.index.clear()
                app.settings.update { it.copy(vaultUri = uri) }
                startup.value = Startup.Ready
            }
            if (startup.value == Startup.Ready) reconcileNow()
        }
    }

    fun selectLectures(uri: String) = launch {
        app.lectures.open(uri)
        app.settings.update { it.copy(lectureUri = uri) }
    }

    fun removeLectures() = launch {
        app.lectures.close()
        app.settings.update { it.copy(lectureUri = null) }
    }

    fun reconcile() = launch { reconcileNow() }

    fun rebuild() = launch { app.index.rebuild(app.settings.settings.first().includeHidden) }

    fun cancelIndexing() = app.index.cancel()

    fun updateSettings(transform: (AppSettings) -> AppSettings) = launch { app.settings.update(transform) }

    fun setIncludeHidden(enabled: Boolean) = launch {
        app.settings.update { it.copy(includeHidden = enabled) }
        app.index.reconcile(enabled)
    }

    fun clearHistory() = launch {
        app.recents.clearHistory()
        app.messages.show("Recent notes cleared")
    }

    private suspend fun restoreVault(uri: String): Startup = try {
        app.vault.open(uri)
        Startup.Ready
    } catch (_: FolderAccessException) {
        Startup.Welcome("The vault is no longer accessible. Select the folder again.")
    }

    private suspend fun reconcileNow() {
        app.index.reconcile(app.settings.settings.first().includeHidden)
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { app.messages.attempt(block) }
    }
}
