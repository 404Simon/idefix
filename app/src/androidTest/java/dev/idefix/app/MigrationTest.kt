package dev.idefix.app

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.idefix.app.data.database.IdefixDatabase
import dev.idefix.app.data.database.IndexStatus
import dev.idefix.app.data.recents.DefaultRecentFilesRepository
import dev.idefix.app.domain.repository.ReadingPosition
import dev.idefix.app.domain.repository.ScrollPosition
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val NAME = "idefix-migration-test.db"

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation,
        instrumentation.targetContext.getDatabasePath(NAME),
        BundledSQLiteDriver(),
        IdefixDatabase::class,
    )

    @Before
    fun setUp() {
        instrumentation.targetContext.deleteDatabase(NAME)
    }

    @Test
    fun recentNotesAndPositionsSurviveTheUpgrade() = runBlocking {
        helper.createDatabase(1).use {
            it.execSQL(
                """INSERT INTO files (id, document_uri, document_id, relative_path, filename, last_modified, size,
                   fingerprint, index_status, last_indexed_at)
                   VALUES (7, 'content://a', 'a', 'Notes/A.md', 'A.md', 1, 2, 'hash', 'ok', 3)""",
            )
            it.execSQL(
                """INSERT INTO recent_files (file_id, document_uri, relative_path, filename, opened_at, cursor_line,
                   cursor_offset, scroll_offset) VALUES (7, 'content://a', 'Notes/A.md', 'A.md', 5, 1, 11, 22)""",
            )
        }
        helper.runMigrationsAndValidate(3).close()

        val database = IdefixDatabase.build(instrumentation.targetContext, NAME)
        try {
            val recent = database.recentDao().observe().first().single()
            assertEquals("Notes/A.md", recent.relativePath)
            assertEquals(
                ReadingPosition(11, ScrollPosition(item = 0, offset = 22)),
                DefaultRecentFilesRepository(database.recentDao()).recordOpen(recent.fileId),
            )
            assertEquals(IndexStatus.OK, database.fileDao().getAll().single().status)
        } finally {
            database.close()
        }
    }
}
