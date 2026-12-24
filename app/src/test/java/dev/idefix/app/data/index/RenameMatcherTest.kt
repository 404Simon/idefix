package dev.idefix.app.data.index

import dev.idefix.app.data.database.FileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RenameMatcherTest {

    private fun file(id: Long, path: String, fingerprint: String, size: Long) = FileEntity(
        id = id,
        uri = "content://$path",
        relativePath = path,
        lastModified = 1,
        size = size,
        fingerprint = fingerprint,
    )

    @Test
    fun uniqueFingerprintIsDetectedAsRename() {
        val old = file(1, "old.md", "hash", 10)
        val new = file(2, "new.md", "hash", 10)
        assertEquals(listOf(RenameMatcher.Rename(old, new)), RenameMatcher.detectRenames(listOf(old), listOf(new)))
    }

    @Test
    fun ambiguousFingerprintsAreNotMerged() {
        val stale = listOf(file(1, "a.md", "same", 5), file(2, "b.md", "same", 5))
        assertTrue(RenameMatcher.detectRenames(stale, listOf(file(3, "c.md", "same", 5))).isEmpty())
    }

    @Test
    fun differentSizeBreaksTheMatch() {
        val stale = listOf(file(1, "a.md", "hash", 5))
        assertTrue(RenameMatcher.detectRenames(stale, listOf(file(2, "b.md", "hash", 6))).isEmpty())
    }

    @Test
    fun noCandidatesNoRenames() {
        assertTrue(RenameMatcher.detectRenames(emptyList(), emptyList()).isEmpty())
    }
}
