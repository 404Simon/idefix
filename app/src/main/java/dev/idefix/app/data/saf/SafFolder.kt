package dev.idefix.app.data.saf

import android.content.Context
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import androidx.core.net.toUri
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.FolderInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.InputStream

private const val MAX_TEXT_BYTES = 16 * 1024 * 1024
private const val READ_WRITE = FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION

private val PROJECTION = arrayOf(
    Document.COLUMN_DOCUMENT_ID,
    Document.COLUMN_DISPLAY_NAME,
    Document.COLUMN_MIME_TYPE,
    Document.COLUMN_LAST_MODIFIED,
    Document.COLUMN_SIZE,
)

data class SafDocument(
    val uri: Uri,
    val name: String,
    val mimeType: String?,
    val lastModified: Long?,
    val size: Long?,
) {
    val isDirectory: Boolean get() = mimeType == Document.MIME_TYPE_DIR
}

class SafFolder(context: Context, private val label: String) {

    private val resolver = context.applicationContext.contentResolver
    private val _info = MutableStateFlow<FolderInfo?>(null)
    val info: StateFlow<FolderInfo?> = _info.asStateFlow()

    val root: Uri
        get() = rootOf((info.value?.uri ?: throw FolderAccessException("No $label folder selected")).toUri())

    fun open(uri: String): FolderInfo {
        val tree = uri.toUri()
        listOf(READ_WRITE, FLAG_GRANT_READ_URI_PERMISSION).firstOrNull { flags ->
            runCatching { resolver.takePersistableUriPermission(tree, flags) }.isSuccess
        }
        val document = access("open the $label folder") { find(rootOf(tree)) }
        return FolderInfo(uri, document.name).also { _info.value = it }
    }

    fun close() {
        val uri = info.value?.uri ?: return
        runCatching { resolver.releasePersistableUriPermission(uri.toUri(), READ_WRITE) }
        _info.value = null
    }

    fun find(document: Uri): SafDocument? = runCatching {
        query(document)?.use { if (it.moveToFirst()) it.toDocument { document } else null }
    }.getOrNull()

    fun children(folder: Uri): List<SafDocument> = access("read ${folder.lastPathSegment}") {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getDocumentId(folder))
        query(children)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    cursor.toDocument { DocumentsContract.buildDocumentUriUsingTree(folder, it) }?.let(::add)
                }
            }
        }
    }

    fun readText(document: Uri, name: String): String = access("read $name") {
        resolver.openInputStream(document)?.use { it.readLimited(name) }?.decodeToString()
    }

    fun writeText(document: Uri, name: String, content: String) = access("save $name") {
        resolver.openOutputStream(document, "wt")?.use { it.write(content.toByteArray()) }
    }

    fun create(folder: Uri, mimeType: String, name: String): SafDocument = access("create $name") {
        DocumentsContract.createDocument(resolver, folder, mimeType, name)?.let(::find)
    }

    fun rename(document: Uri, name: String): SafDocument = access("rename to $name") {
        DocumentsContract.renameDocument(resolver, document, name)?.let(::find)
    }

    fun delete(document: Uri, name: String) = access("delete $name") {
        DocumentsContract.deleteDocument(resolver, document).takeIf { it }
    }

    private fun query(uri: Uri): Cursor? = resolver.query(uri, PROJECTION, null, null, null)

    private fun rootOf(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun Cursor.toDocument(uri: (documentId: String) -> Uri): SafDocument? = SafDocument(
        uri = uri(getStringOrNull(0) ?: return null),
        name = getStringOrNull(1) ?: return null,
        mimeType = getStringOrNull(2),
        lastModified = getLongOrNull(3),
        size = getLongOrNull(4),
    )

    private fun InputStream.readLimited(name: String): ByteArray {
        val output = ByteArrayOutputStream()
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = read(chunk)
            if (read < 0) return output.toByteArray()
            if (output.size() + read > MAX_TEXT_BYTES) {
                throw FolderAccessException("$name is larger than ${MAX_TEXT_BYTES / (1024 * 1024)} MB")
            }
            output.write(chunk, 0, read)
        }
    }

    private fun <T : Any> access(action: String, block: () -> T?): T = try {
        block() ?: throw FolderAccessException("Could not $action")
    } catch (e: FolderAccessException) {
        throw e
    } catch (e: SecurityException) {
        throw FolderAccessException("Could not $action: permission denied", e)
    } catch (e: Exception) {
        throw FolderAccessException("Could not $action: ${e.message}", e)
    }
}
