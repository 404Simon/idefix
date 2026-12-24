package dev.idefix.app.domain.model

data class FolderInfo(val uri: String, val displayName: String)

class FolderAccessException(message: String, cause: Throwable? = null) : Exception(message, cause)
