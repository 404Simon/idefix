package dev.idefix.app.data.vault

import android.content.Context
import androidx.core.net.toUri
import dev.idefix.app.data.saf.SafDocument
import dev.idefix.app.data.saf.SafFolder
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.FolderInfo
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.ScanResult
import dev.idefix.app.domain.model.VaultFile
import dev.idefix.app.domain.repository.VaultRepository
import dev.idefix.app.util.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class SafVaultRepository(context: Context) : VaultRepository {

    private val saf = SafFolder(context, "vault")
    override val vault: StateFlow<FolderInfo?> = saf.info

    override suspend fun open(uri: String): FolderInfo = withContext(Dispatchers.IO) { saf.open(uri) }

    override suspend fun scan(
        includeHidden: Boolean,
        onFile: (VaultFile) -> Unit,
    ): ScanResult = withContext(Dispatchers.IO) {
        val files = ArrayList<VaultFile>()
        val unreadable = LinkedHashMap<String, String>()
        val pending = ArrayDeque<Pair<String, List<SafDocument>>>()
        pending += "" to saf.children(saf.root)
        while (pending.isNotEmpty()) {
            val (path, children) = pending.removeLast()
            for (child in children) {
                ensureActive()
                if (!includeHidden && MimeTypes.isHiddenName(child.name)) continue
                val childPath = join(path, child.name)
                if (child.isDirectory) {
                    try {
                        pending += childPath to saf.children(child.uri)
                    } catch (e: FolderAccessException) {
                        unreadable[childPath] = e.message.orEmpty()
                    }
                } else if (MimeTypes.isMarkdownName(child.name)) {
                    files += child.toVaultFile(path).also(onFile)
                }
            }
        }
        ScanResult(files, unreadable)
    }

    override suspend fun readText(note: NoteRef): String = withContext(Dispatchers.IO) {
        saf.readText(note.uri.toUri(), note.filename)
    }

    override suspend fun writeText(note: NoteRef, content: String) = withContext(Dispatchers.IO) {
        saf.writeText(note.uri.toUri(), note.filename, content)
    }

    override suspend fun createNote(folder: String, name: String, content: String): VaultFile =
        withContext(Dispatchers.IO) {
            val parent = (if (folder.isEmpty()) saf.root else saf.find(folder)?.takeIf(SafDocument::isDirectory)?.uri)
                ?: throw FolderAccessException("Folder not found: $folder")
            val taken = saf.children(parent).mapTo(HashSet()) { it.name.lowercase() }
            val desired = MimeTypes.normalizeMarkdownName(name)
            saf.create(parent, MimeTypes.MARKDOWN, uniqueName(desired, taken))
                .toVaultFile(folder)
                .also { if (content.isNotEmpty()) writeText(it, content) }
        }

    override suspend fun rename(note: NoteRef, newName: String): VaultFile = withContext(Dispatchers.IO) {
        saf.rename(note.uri.toUri(), MimeTypes.normalizeMarkdownName(newName)).toVaultFile(note.folder)
    }

    override suspend fun delete(note: NoteRef) = withContext<Unit>(Dispatchers.IO) {
        saf.delete(note.uri.toUri(), note.filename)
    }

    override suspend fun resolve(relativePath: String): VaultFile? = withContext(Dispatchers.IO) {
        saf.find(relativePath)
            ?.takeIf { MimeTypes.isMarkdownName(it.name) }
            ?.toVaultFile(relativePath.substringBeforeLast('/', ""))
    }

    override suspend fun locate(note: NoteRef): VaultFile? = withContext(Dispatchers.IO) {
        saf.find(note.uri.toUri())?.toVaultFile(note.folder) ?: resolve(note.relativePath)
    }

    private fun SafFolder.find(relativePath: String): SafDocument? {
        var document: SafDocument? = null
        for (segment in relativePath.split('/').filter(String::isNotBlank)) {
            val siblings = children(document?.uri ?: root)
            document = siblings.firstOrNull { it.name == segment }
                ?: siblings.firstOrNull { it.name.equals(segment, ignoreCase = true) }
                ?: return null
        }
        return document
    }

    private fun SafDocument.toVaultFile(parent: String) =
        VaultFile(uri.toString(), join(parent, name), lastModified, size)

    private fun join(parent: String, name: String) = if (parent.isEmpty()) name else "$parent/$name"

    private fun uniqueName(desired: String, taken: Set<String>): String {
        val base = MimeTypes.displayNameWithoutExtension(desired)
        val extension = desired.removePrefix(base)
        return generateSequence(2) { it + 1 }
            .map { "$base $it$extension" }
            .let { sequenceOf(desired) + it }
            .first { it.lowercase() !in taken }
    }
}
