package dev.idefix.app.data.lectures

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import dev.idefix.app.data.saf.SafFolder
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.FolderInfo
import dev.idefix.app.domain.model.LectureEntry
import dev.idefix.app.domain.model.LectureEntryKind
import dev.idefix.app.domain.model.LectureKinds
import dev.idefix.app.domain.repository.LectureRepository
import dev.idefix.app.util.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

private const val BINARY_PROBE_LENGTH = 8 * 1024

class SafLectureRepository(context: Context) : LectureRepository {

    private val saf = SafFolder(context, "lectures")
    override val folder: StateFlow<FolderInfo?> = saf.info

    override suspend fun open(uri: String): FolderInfo = withContext(Dispatchers.IO) { saf.open(uri) }

    override suspend fun close() = withContext(Dispatchers.IO) { saf.close() }

    override suspend fun listLectures(): List<LectureEntry> = withContext(Dispatchers.IO) {
        entries(saf.root, "").filter(LectureEntry::isDirectory)
    }

    override suspend fun listChildren(folder: LectureEntry): List<LectureEntry> = withContext(Dispatchers.IO) {
        entries(folder.uri.toUri(), folder.relativePath)
    }

    override suspend fun readText(file: LectureEntry): String = withContext(Dispatchers.IO) {
        val text = saf.readText(file.uri.toUri(), file.name)
        if ('\u0000' in text.take(BINARY_PROBE_LENGTH)) {
            throw FolderAccessException("${file.name} does not look like a text file")
        }
        text
    }

    private fun entries(folder: Uri, path: String): List<LectureEntry> = saf.children(folder)
        .filterNot { MimeTypes.isHiddenName(it.name) }
        .map {
            LectureEntry(
                uri = it.uri.toString(),
                relativePath = if (path.isEmpty()) it.name else "$path/${it.name}",
                mimeType = it.mimeType,
                lastModified = it.lastModified,
                size = it.size,
                kind = if (it.isDirectory) LectureEntryKind.DIRECTORY else LectureKinds.classify(it.name, it.mimeType),
            )
        }
        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
}
