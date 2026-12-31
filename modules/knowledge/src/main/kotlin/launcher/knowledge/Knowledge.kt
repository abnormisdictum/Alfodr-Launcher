package launcher.knowledge

import android.database.SQLException
import androidx.sqlite.SQLiteStatement
import java.io.File
import java.util.UUID
import launcher.contracts.Document
import launcher.contracts.DocumentCollection
import launcher.contracts.DocumentKind
import launcher.contracts.Meaning
import launcher.contracts.OpenDocument
import launcher.contracts.PAGE_END
import launcher.contracts.Passage
import launcher.contracts.Problem
import launcher.contracts.Reading

/** Keeps the person's documents in the database [file] on this phone, and finds passages in them by their words, and with the [addOn] to SQLite also by their meaning. */
class Knowledge(private val file: File, private val addOn: String) {
    private var usesAddOn = false
    private var database = Database(file)

    @Synchronized fun collections(): List<DocumentCollection> = safely {
        rows("SELECT id, name, (SELECT count(*) FROM documents WHERE collection = collections.id) FROM collections ORDER BY name COLLATE NOCASE") { DocumentCollection(it.getText(0), it.getText(1), it.getLong(2).toInt()) }
    }

    /** Makes a collection called [name]. */
    @Synchronized fun collect(name: String): DocumentCollection = safely {
        DocumentCollection(UUID.randomUUID().toString(), named(name)).also { change("INSERT INTO collections VALUES(?, ?)", it.id, it.name) }
    }

    @Synchronized fun rename(collection: DocumentCollection, name: String) = safely { change("UPDATE collections SET name = ? WHERE id = ?", named(name), collection.id) }

    /** Deletes [collection] with all its documents. */
    @Synchronized fun drop(collection: DocumentCollection) = safely {
        together {
            change("DELETE FROM passages WHERE document IN (SELECT id FROM documents WHERE collection = ?)", collection.id)
            change("DELETE FROM documents WHERE collection = ?", collection.id)
            change("DELETE FROM collections WHERE id = ?", collection.id)
        }
    }

    /** What is in the [collection] with this id, the latest first. */
    @Synchronized fun documents(collection: String): List<Document> = safely {
        rows("SELECT $OF_DOCUMENT FROM documents WHERE collection = ? ORDER BY at DESC", collection) { document(it) }
    }

    @Synchronized fun open(id: String): OpenDocument = safely {
        rows("SELECT $OF_DOCUMENT, text FROM documents WHERE id = ?", id) { OpenDocument(document(it), it.getText(7)) }
    }.firstOrNull() ?: throw Problem("That document isn't on this phone any more.")

    /** Keeps [document] with this [text] in place of the one with its id, or as a new one. */
    @Synchronized fun keep(document: Document, text: String) = safely {
        val title = named(document.title)
        val pages = text.split(PAGE_END).map(::passagesOf)
        if (pages.all { it.isEmpty() }) throw Problem("There is no text in it.")
        together {
            forget(document.id)
            change("INSERT INTO documents(id, collection, title, kind, at, text, address, pages) VALUES(?, ?, ?, ?, ?, ?, ?, ?)", document.id, document.collection, title, document.kind.name, document.at, text, document.address, if (pages.size > 1 || document.kind == DocumentKind.PDF) pages.size else 0)
            pages.forEachIndexed { index, passages ->
                passages.forEach { passage ->
                    change("INSERT INTO passages(title, text, document) VALUES(?, ?, ?)", title, passage, document.id)
                    if (pages.size > 1) change("INSERT INTO places VALUES(last_insert_rowid(), ?, ?)", document.id, index + 1)
                }
            }
        }
    }

    @Synchronized fun drop(document: Document) = safely { together { forget(document.id) } }

    /** Switches the add-on [on] or off. Gives whether it is as wanted: an add-on that doesn't work is left out. */
    @Synchronized fun useAddOn(on: Boolean): Boolean = safely {
        if (on != usesAddOn) {
            close()
            database = Database(file, addOn.takeIf { on })
            usesAddOn = on
        }
        !on || database.hasAddOn
    }

    /** Passages that [model] hasn't read yet, [most] at most. */
    @Synchronized fun unread(model: String, most: Int): List<Unread> = safely {
        rows("SELECT rowid, document, title, text FROM passages WHERE rowid NOT IN (SELECT passage FROM meanings WHERE model = ?) LIMIT ?", model, most) { Unread(it.getLong(0), it.getText(1), it.getText(2), it.getText(3), mannerOf(model)) }
    }

    /** Keeps what [passage] means, unless that was changed or deleted meanwhile. */
    @Synchronized fun understand(passage: Unread, meaning: Meaning) = safely {
        change("INSERT OR REPLACE INTO meanings SELECT rowid, document, ?, ? FROM passages WHERE rowid = ? AND document = ? AND title = ? AND text = ?", meaning.model, bytes(meaning.numbers), passage.number, passage.document, passage.title, passage.text)
    }

    /** How many passages [model] has read, of how many. */
    @Synchronized fun reading(model: String): Reading = safely {
        rows("SELECT (SELECT count(*) FROM meanings WHERE model = ?), (SELECT count(*) FROM passages)", model) { Reading(it.getLong(0).toInt(), it.getLong(1).toInt()) }.single()
    }

    /** Forgets what every passage means. */
    @Synchronized fun forgetMeanings() = safely { change("DELETE FROM meanings") }

    /** The passages that fit [words] best, and their [meaning] if that is known, [most] at most, from all collections but those whose ids are in [without]. */
    @Synchronized fun search(words: String, without: Set<String>, most: Int, meaning: Meaning? = null): List<Passage> = safely {
        val near = if (meaning != null && database.hasAddOn) near(meaning, without) else emptyList()
        together(fitting(words, without), near).take(most).flatMap { number ->
            rows("SELECT text, title || coalesce(', page ' || (SELECT page FROM places WHERE passage = passages.rowid), ''), document FROM passages WHERE rowid = ?", number) { Passage(it.getText(0), it.getText(1), it.getText(2)) }
        }
    }

    /** The numbers of the passages with any of [words], the best first. A word in a document's title counts more. */
    private fun Database.fitting(words: String, without: Set<String>): List<Long> {
        val query = queryFor(words).ifEmpty { return emptyList() }
        return rows(
            "SELECT passages.rowid FROM passages JOIN documents ON documents.id = passages.document WHERE passages MATCH ? AND documents.collection NOT IN (${without.joinToString { "?" }}) ORDER BY bm25(passages, 3.0, 1.0) LIMIT ?",
            query, *without.toTypedArray(), MOST_COMPARED,
        ) { it.getLong(0) }
    }

    /** The numbers of the passages that mean about the same as [meaning], the nearest first. A server may put another model behind the same name: what has another length can't be compared. */
    private fun Database.near(meaning: Meaning, without: Set<String>): List<Long> {
        val vector = bytes(meaning.numbers)
        return rows(
            "SELECT passage, CASE WHEN length(vector) = ? THEN vec_distance_cosine(vector, ?) END AS distance FROM meanings JOIN documents ON documents.id = meanings.document WHERE model = ? AND documents.collection NOT IN (${without.joinToString { "?" }}) AND distance < ? ORDER BY distance LIMIT ?",
            vector.size, vector, meaning.model, *without.toTypedArray(), mannerOf(meaning.model).far, MOST_COMPARED,
        ) { it.getLong(0) }
    }

    /** Deletes everything, also when it can't be read any more. */
    @Synchronized fun clear() {
        database.close()
        val gone = listOf("", "-journal", "-wal", "-shm").map { File(file.path + it) }.all { it.delete() || !it.exists() }
        database = Database(file, addOn.takeIf { usesAddOn })
        if (!gone) throw Problem("The phone couldn't delete your documents.")
    }

    private fun Database.forget(id: String) {
        change("DELETE FROM passages WHERE document = ?", id)
        change("DELETE FROM documents WHERE id = ?", id)
    }

    private fun document(row: SQLiteStatement) = Document(row.getText(0), row.getText(1), row.getText(2), DocumentKind.valueOf(row.getText(3)), row.getLong(4), row.getText(5), row.getLong(6).toInt())

    private fun named(name: String) = name.replace(Regex("\\s+"), " ").trim().ifEmpty { throw Problem("Give it a name first.") }

    /** A full phone or a damaged file is no fault of this module. */
    private fun <T> safely(work: Database.() -> T): T = try {
        database.work()
    } catch (failure: SQLException) {
        throw Problem("The phone can't use its documents. If its storage isn't full and that stays so, delete all documents in Settings, Knowledge, and begin anew.", cause = failure)
    }

    private companion object {
        /** How many passages of each kind of search are put together. */
        const val MOST_COMPARED = 20

        /** What the list of documents needs of each, in the order that [document] reads it. */
        const val OF_DOCUMENT = "id, collection, title, kind, at, address, pages"
    }
}
