package launcher.knowledge

import android.database.SQLException
import java.io.File
import java.util.UUID
import launcher.contracts.Document
import launcher.contracts.DocumentCollection
import launcher.contracts.DocumentKind
import launcher.contracts.OpenDocument
import launcher.contracts.Passage
import launcher.contracts.Problem

/** Keeps the person's documents in the database [file] on this phone, and finds passages in them by their words. */
class Knowledge(private val file: File) {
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
        rows("SELECT id, collection, title, kind, at FROM documents WHERE collection = ? ORDER BY at DESC", collection) { Document(it.getText(0), it.getText(1), it.getText(2), DocumentKind.valueOf(it.getText(3)), it.getLong(4)) }
    }

    @Synchronized fun open(id: String): OpenDocument = safely {
        rows("SELECT id, collection, title, kind, at, text FROM documents WHERE id = ?", id) { OpenDocument(Document(it.getText(0), it.getText(1), it.getText(2), DocumentKind.valueOf(it.getText(3)), it.getLong(4)), it.getText(5)) }
    }.firstOrNull() ?: throw Problem("That document isn't on this phone any more.")

    /** Keeps [document] with this [text] in place of the one with its id, or as a new one. */
    @Synchronized fun keep(document: Document, text: String) = safely {
        val title = named(document.title)
        val passages = passagesOf(text)
        if (passages.isEmpty()) throw Problem("There is no text in it.")
        together {
            forget(document.id)
            change("INSERT INTO documents VALUES(?, ?, ?, ?, ?, ?)", document.id, document.collection, title, document.kind.name, document.at, text)
            passages.forEach { change("INSERT INTO passages(title, text, document) VALUES(?, ?, ?)", title, it, document.id) }
        }
    }

    @Synchronized fun drop(document: Document) = safely { together { forget(document.id) } }

    /** The passages that fit [words] best, [most] at most, from all collections but those whose ids are in [without]. A word in a document's title counts more. */
    @Synchronized fun search(words: String, without: Set<String>, most: Int): List<Passage> {
        val query = queryFor(words).ifEmpty { return emptyList() }
        return safely {
            rows(
                "SELECT passages.text, passages.title, passages.document FROM passages JOIN documents ON documents.id = passages.document WHERE passages MATCH ? AND documents.collection NOT IN (${without.joinToString { "?" }}) ORDER BY bm25(passages, 3.0, 1.0) LIMIT ?",
                query, *without.toTypedArray(), most,
            ) { Passage(it.getText(0), it.getText(1), it.getText(2)) }
        }
    }

    /** Deletes everything, also when it can't be read any more. */
    @Synchronized fun clear() {
        // A database that never opened has nothing to close.
        try { database.close() } catch (_: SQLException) { }
        val gone = listOf("", "-journal", "-wal", "-shm").map { File(file.path + it) }.all { it.delete() || !it.exists() }
        database = Database(file)
        if (!gone) throw Problem("The phone couldn't delete your documents.")
    }

    private fun Database.forget(id: String) {
        change("DELETE FROM passages WHERE document = ?", id)
        change("DELETE FROM documents WHERE id = ?", id)
    }

    private fun named(name: String) = name.replace(Regex("\\s+"), " ").trim().ifEmpty { throw Problem("Give it a name first.") }

    /** A full phone or a damaged file is no fault of this module. */
    private fun <T> safely(work: Database.() -> T): T = try {
        database.work()
    } catch (failure: SQLException) {
        throw Problem("The phone can't use its documents. If its storage isn't full and that stays so, delete all documents in Settings, Knowledge, and begin anew.", cause = failure)
    }
}
