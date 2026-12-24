package dev.idefix.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.idefix.app.domain.model.AppSettings
import dev.idefix.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.idefixSettings: DataStore<Preferences> by preferencesDataStore(
    name = "idefix_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

private val VAULT_URI = stringPreferencesKey("vault_uri")
private val LECTURE_URI = stringPreferencesKey("lecture_uri")
private val THEME = stringPreferencesKey("theme")
private val INCLUDE_HIDDEN = booleanPreferencesKey("include_hidden")
private val CASE_SENSITIVE = booleanPreferencesKey("case_sensitive")
private val LAST_SEARCH_MODE = stringPreferencesKey("last_search_mode")

class DataStoreSettingsRepository(context: Context) : SettingsRepository {

    private val dataStore = context.applicationContext.idefixSettings

    override val settings: Flow<AppSettings> = dataStore.data.map { it.toSettings() }.distinctUntilChanged()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { it.write(transform(it.toSettings())) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            vaultUri = this[VAULT_URI],
            lectureUri = this[LECTURE_URI],
            theme = enumOr(this[THEME], defaults.theme),
            includeHidden = this[INCLUDE_HIDDEN] ?: defaults.includeHidden,
            caseSensitiveSearch = this[CASE_SENSITIVE] ?: defaults.caseSensitiveSearch,
            lastSearchMode = enumOr(this[LAST_SEARCH_MODE], defaults.lastSearchMode),
        )
    }

    private fun MutablePreferences.write(settings: AppSettings) {
        setOrRemove(VAULT_URI, settings.vaultUri)
        setOrRemove(LECTURE_URI, settings.lectureUri)
        this[THEME] = settings.theme.name
        this[INCLUDE_HIDDEN] = settings.includeHidden
        this[CASE_SENSITIVE] = settings.caseSensitiveSearch
        this[LAST_SEARCH_MODE] = settings.lastSearchMode.name
    }

    private fun MutablePreferences.setOrRemove(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
