package dev.idefix.app.domain.repository

import dev.idefix.app.domain.model.FolderInfo
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.ScanResult
import dev.idefix.app.domain.model.VaultFile
import kotlinx.coroutines.flow.StateFlow

interface VaultRepository {
    val vault: StateFlow<FolderInfo?>

    suspend fun open(uri: String): FolderInfo

    suspend fun scan(includeHidden: Boolean, onFile: (VaultFile) -> Unit = {}): ScanResult

    suspend fun readText(note: NoteRef): String

    suspend fun writeText(note: NoteRef, content: String)

    suspend fun createNote(folder: String, name: String, content: String = ""): VaultFile

    suspend fun rename(note: NoteRef, newName: String): VaultFile

    suspend fun delete(note: NoteRef)

    suspend fun resolve(relativePath: String): VaultFile?

    suspend fun locate(note: NoteRef): VaultFile?
}
