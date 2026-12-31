package launcher.knowledge

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File

/** The database in [file], with what it takes to speak SQL to it. */
internal class Database(private val file: File) {
    private val connection: SQLiteConnection by lazy(::opened)

    /** Does [sql] with [values], and gives what [read] makes of each row. */
    fun <T> rows(sql: String, vararg values: Any, read: (SQLiteStatement) -> T): List<T> = connection.prepare(sql).use { statement ->
        values.forEachIndexed { index, value -> if (value is Number) statement.bindLong(index + 1, value.toLong()) else statement.bindText(index + 1, value.toString()) }
        buildList { while (statement.step()) add(read(statement)) }
    }

    fun change(sql: String, vararg values: Any) { rows(sql, *values) {} }

    /** Does all of [work] or, when something goes wrong, nothing. */
    fun <T> together(work: () -> T): T {
        connection.execSQL("BEGIN IMMEDIATE")
        try {
            return work().also { connection.execSQL("COMMIT") }
        } catch (failure: Throwable) {
            // After some faults, SQLite has gone back by itself already.
            if (connection.inTransaction()) connection.execSQL("ROLLBACK")
            throw failure
        }
    }

    fun close() = connection.close()

    private fun opened(): SQLiteConnection {
        file.parentFile?.mkdirs()
        val fresh = BundledSQLiteDriver().open(file.path)
        try {
            BEFORE_USE.forEach(fresh::execSQL)
            val version = fresh.prepare("PRAGMA user_version").use { it.step(); it.getLong(0) }
            if (version < 1) VERSION_1.forEach(fresh::execSQL)
        } catch (failure: Throwable) {
            fresh.close()
            throw failure
        }
        return fresh
    }

    private companion object {
        /** What is deleted is overwritten, so that nothing of it stays in the file. */
        val BEFORE_USE = listOf("PRAGMA secure_delete = ON", "PRAGMA foreign_keys = ON")

        /** The number of a passage never changes while its document stays as it is, so other tables can refer to it. */
        val VERSION_1 = listOf(
            "BEGIN",
            "CREATE TABLE collections(id TEXT PRIMARY KEY, name TEXT NOT NULL)",
            "CREATE TABLE documents(id TEXT PRIMARY KEY, collection TEXT NOT NULL REFERENCES collections(id), title TEXT NOT NULL, kind TEXT NOT NULL, at INTEGER NOT NULL, text TEXT NOT NULL)",
            "CREATE VIRTUAL TABLE passages USING fts5(title, text, document UNINDEXED, tokenize = 'porter unicode61 remove_diacritics 2')",
            "INSERT INTO passages(passages, rank) VALUES('secure-delete', 1)",
            "PRAGMA user_version = 1",
            "COMMIT",
        )
    }
}
