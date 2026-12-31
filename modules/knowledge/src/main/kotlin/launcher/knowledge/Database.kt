package launcher.knowledge

import android.database.SQLException
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File

/** The database in [file], with what it takes to speak SQL to it, and with the [addOn] for vectors if that is wanted. */
internal class Database(private val file: File, private val addOn: String? = null) {
    private val opening = lazy(::opened)
    private val connection: SQLiteConnection by opening

    /** Whether the add-on is there and works. */
    val hasAddOn: Boolean get() = addOn != null && rows("SELECT count(*) FROM pragma_function_list WHERE name = 'vec_distance_cosine'") { it.getLong(0) }.single() > 0

    /** Does [sql] with [values], and gives what [read] makes of each row. */
    fun <T> rows(sql: String, vararg values: Any, read: (SQLiteStatement) -> T): List<T> = connection.prepare(sql).use { statement ->
        values.forEachIndexed { index, value ->
            when (value) {
                is Double -> statement.bindDouble(index + 1, value)
                is Number -> statement.bindLong(index + 1, value.toLong())
                is ByteArray -> statement.bindBlob(index + 1, value)
                else -> statement.bindText(index + 1, value.toString())
            }
        }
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

    fun close() { if (opening.isInitialized()) connection.close() }

    private fun opened(): SQLiteConnection {
        file.parentFile?.mkdirs()
        val fresh = connected()
        try {
            BEFORE_USE.forEach(fresh::execSQL)
            val version = fresh.prepare("PRAGMA user_version").use { it.step(); it.getLong(0) }
            if (version < 1) VERSION_1.forEach(fresh::execSQL)
            if (version < 2) VERSION_2.forEach(fresh::execSQL)
            if (version < 3) VERSION_3.forEach(fresh::execSQL)
        } catch (failure: Throwable) {
            fresh.close()
            throw failure
        }
        return fresh
    }

    /** Without its add-on, the database still finds everything by its words. */
    private fun connected(): SQLiteConnection {
        if (addOn != null) try { return BundledSQLiteDriver().apply { addExtension(addOn, "sqlite3_vec_init") }.open(file.path) } catch (_: SQLException) { }
        return BundledSQLiteDriver().open(file.path)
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

        /** What the search model made of each passage. These numbers go with their document. */
        val VERSION_2 = listOf(
            "BEGIN",
            "CREATE TABLE meanings(passage INTEGER PRIMARY KEY, document TEXT NOT NULL REFERENCES documents(id) ON DELETE CASCADE, model TEXT NOT NULL, vector BLOB NOT NULL)",
            "CREATE INDEX meanings_of_document ON meanings(document)",
            "PRAGMA user_version = 2",
            "COMMIT",
        )

        /** Where a web page is, how many pages a document has, and on which of them a passage is. */
        val VERSION_3 = listOf(
            "BEGIN",
            "ALTER TABLE documents ADD COLUMN address TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE documents ADD COLUMN pages INTEGER NOT NULL DEFAULT 0",
            "CREATE TABLE places(passage INTEGER PRIMARY KEY, document TEXT NOT NULL REFERENCES documents(id) ON DELETE CASCADE, page INTEGER NOT NULL)",
            "CREATE INDEX places_of_document ON places(document)",
            "PRAGMA user_version = 3",
            "COMMIT",
        )
    }
}
