package dev.idefix.app.data.index

import dev.idefix.app.data.database.FileEntity

object RenameMatcher {

    data class Rename(val old: FileEntity, val new: FileEntity)

    fun detectRenames(stale: List<FileEntity>, fresh: List<FileEntity>): List<Rename> {
        val freshByContent = fresh.uniqueByContent()
        return stale.uniqueByContent().mapNotNull { (content, old) ->
            freshByContent[content]?.let { Rename(old, it) }
        }
    }

    private fun List<FileEntity>.uniqueByContent() = groupBy { it.fingerprint to it.size }
        .filterValues { it.size == 1 }
        .mapValues { it.value.single() }
}
