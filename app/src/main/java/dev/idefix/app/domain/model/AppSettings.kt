package dev.idefix.app.domain.model

data class AppSettings(
    val vaultUri: String? = null,
    val lectureUri: String? = null,
    val theme: ThemeMode = ThemeMode.DARK,
    val includeHidden: Boolean = false,
    val caseSensitiveSearch: Boolean = false,
    val lastSearchMode: SearchMode = SearchMode.FILENAME,
)
