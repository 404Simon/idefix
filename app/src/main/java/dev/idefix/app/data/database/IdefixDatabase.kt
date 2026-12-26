package dev.idefix.app.data.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.DeleteTable
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL

@Database(
    entities = [FileEntity::class, RecentFileEntity::class],
    version = 3,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = IdefixDatabase.DropDuplicatedColumns::class),
        AutoMigration(from = 2, to = 3),
    ],
)
abstract class IdefixDatabase : RoomDatabase() {
    abstract fun fileDao(): FileDao
    abstract fun ftsDao(): FtsDao
    abstract fun recentDao(): RecentDao

    @DeleteTable(tableName = "recent_searches")
    @DeleteColumn(tableName = "files", columnName = "document_id")
    @DeleteColumn(tableName = "files", columnName = "filename")
    @DeleteColumn(tableName = "recent_files", columnName = "document_uri")
    @DeleteColumn(tableName = "recent_files", columnName = "relative_path")
    @DeleteColumn(tableName = "recent_files", columnName = "filename")
    @DeleteColumn(tableName = "recent_files", columnName = "cursor_line")
    @DeleteColumn(tableName = "recent_files", columnName = "last_match_line")
    class DropDuplicatedColumns : AutoMigrationSpec {
        override fun onPostMigrate(connection: SQLiteConnection) {
            connection.execSQL("UPDATE files SET index_status = UPPER(index_status)")
        }
    }

    companion object {
        private const val CREATE_FTS_SQL = """
            CREATE VIRTUAL TABLE IF NOT EXISTS file_fts USING fts5(
                filename,
                path,
                content,
                tokenize = 'unicode61 remove_diacritics 2'
            )
        """

        fun build(context: Context, name: String = "idefix.db"): IdefixDatabase =
            Room.databaseBuilder(context, IdefixDatabase::class.java, name)
                .setDriver(BundledSQLiteDriver())
                .addCallback(object : Callback() {
                    override fun onOpen(connection: SQLiteConnection) = connection.execSQL(CREATE_FTS_SQL)
                })
                .build()
    }
}
