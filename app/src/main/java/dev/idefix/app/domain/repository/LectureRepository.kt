package dev.idefix.app.domain.repository

import dev.idefix.app.domain.model.FolderInfo
import dev.idefix.app.domain.model.LectureEntry
import kotlinx.coroutines.flow.StateFlow

interface LectureRepository {
    val folder: StateFlow<FolderInfo?>

    suspend fun open(uri: String): FolderInfo

    suspend fun close()

    suspend fun listLectures(): List<LectureEntry>

    suspend fun listChildren(folder: LectureEntry): List<LectureEntry>

    suspend fun readText(file: LectureEntry): String
}
