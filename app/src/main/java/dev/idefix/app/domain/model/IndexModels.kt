package dev.idefix.app.domain.model

sealed interface IndexState {
    data object Idle : IndexState

    data class Running(
        val processed: Int = 0,
        val total: Int? = null,
        val currentPath: String? = null,
    ) : IndexState

    data object Ready : IndexState

    data class Failed(val message: String) : IndexState

    data object Cancelled : IndexState

    val isRunning: Boolean get() = this is Running
}

data class IndexSummary(
    val fileCount: Int = 0,
    val lastIndexedAt: Long? = null,
    val failedCount: Int = 0,
)

data class IndexResult(
    val indexed: Int = 0,
    val removed: Int = 0,
    val failures: List<String> = emptyList(),
)

data class ScanResult(
    val files: List<VaultFile>,
    val unreadableFolders: Map<String, String> = emptyMap(),
)
