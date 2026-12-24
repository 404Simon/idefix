package dev.idefix.app.data.index

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import dev.idefix.app.data.database.FileEntity
import dev.idefix.app.data.database.IdefixDatabase
import dev.idefix.app.data.database.IndexStatus
import dev.idefix.app.domain.model.FolderAccessException
import dev.idefix.app.domain.model.IndexResult
import dev.idefix.app.domain.model.IndexState
import dev.idefix.app.domain.model.IndexSummary
import dev.idefix.app.domain.model.NoteRef
import dev.idefix.app.domain.model.ScanResult
import dev.idefix.app.domain.model.VaultFile
import dev.idefix.app.domain.repository.IndexRepository
import dev.idefix.app.domain.repository.VaultRepository
import dev.idefix.app.sync.SyncCoordinator
import dev.idefix.app.util.Hashing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val BATCH_SIZE = 16

class DefaultIndexRepository(
    private val database: IdefixDatabase,
    private val vault: VaultRepository,
    private val syncCoordinator: SyncCoordinator,
) : IndexRepository {

    private val fileDao = database.fileDao()
    private val ftsDao = database.ftsDao()
    private val recentDao = database.recentDao()

    private val _state = MutableStateFlow<IndexState>(IndexState.Idle)
    override val state: StateFlow<IndexState> = _state.asStateFlow()

    private val _revision = MutableStateFlow(0L)
    override val revision: StateFlow<Long> = _revision.asStateFlow()

    private val writeLock = Mutex()

    @Volatile
    private var activeRun: Job? = null

    override suspend fun rebuild(includeHidden: Boolean): IndexResult = run(includeHidden, force = true)

    override suspend fun reconcile(includeHidden: Boolean): IndexResult = run(includeHidden, force = false)

    override suspend fun reindex(note: NoteRef): Long {
        val file = vault.locate(note) ?: throw FolderAccessException("${note.filename} no longer exists")
        val content = vault.readText(file)
        return write {
            val old = fileDao.find(file.uri, file.relativePath)
            store(file, content, old?.id ?: 0)
        }.id
    }

    override suspend fun move(fileId: Long, target: VaultFile) {
        val content = vault.readText(target)
        write { store(target, content, fileId) }
    }

    override suspend fun remove(fileId: Long) = write {
        delete(fileId)
        recentDao.removeOrphans()
    }

    override suspend fun clear() = write {
        ftsDao.deleteAll()
        fileDao.deleteAll()
        recentDao.clear()
        _state.value = IndexState.Idle
    }

    override suspend fun fileId(note: NoteRef): Long? = fileDao.find(note.uri, note.relativePath)?.id

    override suspend fun summary(): IndexSummary = fileDao.summary()

    override fun cancel() {
        activeRun?.cancel()
    }

    private suspend fun run(includeHidden: Boolean, force: Boolean): IndexResult = exclusive {
        try {
            coroutineScope { async { index(includeHidden, force) }.also { activeRun = it }.await() }
                .also { _state.value = IndexState.Ready }
        } catch (e: CancellationException) {
            _state.value = IndexState.Cancelled
            currentCoroutineContext().ensureActive()
            IndexResult()
        } catch (e: Exception) {
            val message = e.message ?: "Indexing failed"
            _state.value = IndexState.Failed(message)
            IndexResult(failures = listOf(message))
        }
    }

    private suspend fun index(includeHidden: Boolean, force: Boolean): IndexResult {
        val scan = scan(includeHidden)
        val existing = fileDao.getAll()
        val byUri = existing.associateBy { it.uri }
        val byPath = existing.associateBy { it.relativePath }
        val trusted = !force && ftsDao.count() >= existing.size

        val seen = HashSet<Long>()
        val changed = scan.files.map { it to (byUri[it.uri] ?: byPath[it.relativePath]) }.filterNot { (file, old) ->
            (trusted && old != null && old.matches(file)).also { if (it) seen += old!!.id }
        }
        val fresh = ArrayList<FileEntity>()
        var indexed = 0
        val failures = scan.unreadableFolders.values.toMutableList()
        val progress = Progress(total = scan.files.size, processed = scan.files.size - changed.size)

        for (batch in changed.chunked(BATCH_SIZE)) {
            val contents = coroutineScope { batch.map { (file) -> async { read(file) } }.awaitAll() }
            transaction {
                batch.zip(contents) { (file, old), content ->
                    content
                        .onSuccess {
                            val stored = store(file, it, old?.id ?: 0)
                            seen += stored.id
                            indexed++
                            if (old == null) fresh += stored
                        }
                        .onFailure {
                            failures += it.message.orEmpty()
                            if (old != null) seen += fileDao.insert(old.copy(status = IndexStatus.ERROR))
                        }
                }
            }
            progress.advance(batch.size, batch.last().first.relativePath)
        }

        val stale = existing.filter { it.id !in seen && !scan.failedToRead(it) }
        return IndexResult(indexed, removed = prune(stale, fresh), failures)
    }

    private suspend fun scan(includeHidden: Boolean): ScanResult {
        val throttle = ProgressThrottle()
        var found = 0
        _state.value = IndexState.Running()
        return vault.scan(includeHidden) {
            found++
            if (throttle.shouldEmit()) _state.value = IndexState.Running(found, currentPath = it.relativePath)
        }
    }

    private suspend fun read(file: VaultFile): Result<String> = try {
        Result.success(vault.readText(file))
    } catch (e: FolderAccessException) {
        Result.failure(e)
    }

    private suspend fun prune(stale: List<FileEntity>, fresh: List<FileEntity>): Int = transaction {
        val renames = RenameMatcher.detectRenames(stale, fresh)
        for ((old, new) in renames) {
            val content = ftsDao.contentFor(new.id).orEmpty()
            delete(new.id)
            fileDao.insert(new.copy(id = old.id))
            replaceContent(new, content, old.id)
        }
        val removed = stale - renames.mapTo(HashSet()) { it.old }
        removed.forEach { delete(it.id) }
        recentDao.removeOrphans()
        removed.size
    }

    private suspend fun store(file: VaultFile, content: String, id: Long): FileEntity {
        val entity = FileEntity(
            id = id,
            uri = file.uri,
            relativePath = file.relativePath,
            lastModified = file.lastModified,
            size = file.size,
            fingerprint = Hashing.sha256(content),
        )
        val storedId = fileDao.insert(entity)
        replaceContent(file, content, storedId)
        return entity.copy(id = storedId)
    }

    private suspend fun replaceContent(note: NoteRef, content: String, id: Long) {
        ftsDao.delete(id)
        ftsDao.insert(id, note.filename, note.relativePath, content)
    }

    private suspend fun delete(id: Long) {
        ftsDao.delete(id)
        fileDao.delete(id)
    }

    private suspend fun <T> write(block: suspend () -> T): T = exclusive { transaction(block) }

    private suspend fun <T> exclusive(block: suspend () -> T): T = syncCoordinator.track {
        withContext(Dispatchers.IO) {
            writeLock.withLock {
                try {
                    block()
                } finally {
                    _revision.update { it + 1 }
                }
            }
        }
    }

    private suspend fun <T> transaction(block: suspend () -> T): T =
        database.useWriterConnection { it.immediateTransaction { block() } }

    private fun FileEntity.matches(file: VaultFile) = status == IndexStatus.OK &&
        file.lastModified != null && lastModified == file.lastModified && size == file.size

    private fun ScanResult.failedToRead(file: FileEntity) =
        unreadableFolders.keys.any { file.relativePath.startsWith("$it/") }

    private inner class Progress(private val total: Int, private var processed: Int) {
        private val throttle = ProgressThrottle()

        init {
            _state.value = IndexState.Running(processed, total)
        }

        fun advance(count: Int, path: String) {
            processed += count
            if (throttle.shouldEmit()) _state.value = IndexState.Running(processed, total, path)
        }
    }
}
