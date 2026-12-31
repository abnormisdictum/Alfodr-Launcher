package launcher.app

import android.net.Uri
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Action
import launcher.contracts.Document
import launcher.contracts.DocumentCollection
import launcher.contracts.DocumentKind
import launcher.contracts.FileKind
import launcher.contracts.OpenDocument
import launcher.contracts.Passage
import launcher.contracts.Problem
import launcher.contracts.View
import launcher.contracts.collectionHere
import launcher.contracts.collectionOnServer

/** Takes care of the person's documents: shows them, and finds what an agent looks for, on this phone and on the server. */
class KnowledgeKeeper(private val modules: Modules, private val phone: Phone, private val upkeep: Upkeep, private val view: MutableStateFlow<View>, private val run: (suspend () -> Unit) -> Job) {
    private val index = KnowledgeIndex(modules, view)
    private var reading: Job? = null

    /** Shows the collections, and the documents of the one that is open. */
    suspend fun show() {
        val all = modules.knowledge.useAside { it.collections() }
        val open = all.find { it.id == view.value.collection?.id }
        val documents = if (open == null) emptyList() else modules.knowledge.useAside { it.documents(open.id) }
        view.update { it.copy(collections = all, collection = open, documents = documents) }
    }

    /** Has the search model go on with what it hasn't read yet, if the person wants that. */
    fun read() {
        reading?.cancel()
        reading = run { index.read() }
    }

    /** Goes on when the server is back; what went wrong on the phone would only go wrong again. */
    fun refresh() { if (view.value.choices.serverReads && view.value.reading?.problem?.isNotEmpty() == true) read() }

    /** Finds documents also by their meaning from now on, or by their words only. */
    fun findMeaning(on: Boolean) {
        upkeep.choose { it.copy(findsMeaning = on) }
        read()
    }

    /** Has [model] on the server read the documents, or the phone's own when there is none. */
    fun letRead(model: String?) {
        upkeep.choose { it.copy(serverReads = model != null, searchModel = model ?: it.searchModel) }
        read()
    }

    suspend fun readAgain() {
        reading?.cancelAndJoin()
        modules.knowledge.useAside { it.forgetMeanings() }
        read()
    }

    /** Shows which collections the server has. */
    suspend fun lookOnServer() {
        val names = if (modules.settings.use { it.read() }.server == null) null else try {
            modules.library.use { it.collections() }
        } catch (problem: Problem) {
            modules.note("The server's collections can't be listed", problem)
            null
        }
        view.update { it.copy(serverCollections = names) }
    }

    /** Whether there is any document on this phone. */
    fun any() = view.value.collections.any { it.documents > 0 }

    suspend fun collect(name: String) = open(modules.knowledge.useAside { it.collect(name) })

    suspend fun open(collection: DocumentCollection) {
        view.update { it.copy(collection = collection, documents = emptyList()) }
        show()
    }

    suspend fun rename(collection: DocumentCollection, name: String) {
        modules.knowledge.useAside { it.rename(collection, name) }
        show()
    }

    suspend fun drop(collection: DocumentCollection) {
        modules.knowledge.useAside { it.drop(collection) }
        changed()
    }

    /** Opens the document with this [id] and its collection, or an empty note in the collection that is open. */
    suspend fun open(id: String?) {
        val document = if (id == null) OpenDocument(Document(UUID.randomUUID().toString(), opened().id, "", DocumentKind.NOTE, System.currentTimeMillis()), "") else modules.knowledge.useAside { it.open(id) }
        view.update { it.copy(document = document) }
        if (id != null) openCollection(document.document.collection)
    }

    /** Keeps [document], and opens the collection that it is in now. */
    suspend fun keep(document: Document, text: String) {
        modules.knowledge.useAside { it.keep(document.copy(at = System.currentTimeMillis()), text) }
        openCollection(document.collection)
        changed()
    }

    suspend fun drop(document: Document) {
        modules.knowledge.useAside { it.drop(document) }
        changed()
    }

    /** Has the person pick a file, and keeps its text as a new document or [instead] of another; false when they pick none. */
    suspend fun addFile(instead: Document?): Boolean {
        val collection = opened()
        val file = phone.pick(FileKind.FILE, Uri.EMPTY)?.let { address -> modules.files.use { it.about(address) } } ?: return false
        val text = modules.files.useAside { it.text(file) }
        keep(instead ?: Document(UUID.randomUUID().toString(), collection.id, file.name, DocumentKind.FILE, 0), text)
        return true
    }

    suspend fun clear() {
        modules.knowledge.useAside { it.clear() }
        changed()
    }

    /** The passages for [asked]: first those on this phone, which need no server. */
    suspend fun find(asked: Action.SearchKnowledge): List<Passage> {
        val meaning = index.meaningOf(asked.words)
        val here = modules.knowledge.useAside { it.search(asked.words, namesIn(asked.off, collectionHere("")), if (asked.small) FEW else MOST, meaning) }
        return if (asked.small || modules.settings.use { it.read() }.server == null) here else here + onServer(asked)
    }

    /** Shows which documents on this phone were found, until the next request. */
    fun showFound(passages: List<Passage>) {
        val here = passages.filter { it.document.isNotEmpty() }
        view.update { it.copy(found = (it.found + here).distinctBy(Passage::document).take(MOST_SHOWN)) }
    }

    /** A server that can't search is no reason to do without the documents on this phone. */
    private suspend fun onServer(asked: Action.SearchKnowledge): List<Passage> = try {
        modules.library.use { it.search(asked.words, namesIn(asked.off, collectionOnServer(""))) }
    } catch (problem: Problem) {
        if (!any()) throw problem
        modules.note("The server's collections can't be searched", problem)
        emptyList()
    }

    /** The ids or names of the collections in [off] that begin with [kind]. */
    private fun namesIn(off: Set<String>, kind: String) = off.filter { it.startsWith(kind) }.map { it.removePrefix(kind) }.toSet()

    private fun opened() = view.value.collection ?: throw Problem("Open a collection first.")

    private suspend fun openCollection(id: String) = view.value.collections.find { it.id == id }?.let { open(it) }

    /** What was found before may be gone now. */
    private suspend fun changed() {
        view.update { it.copy(found = emptyList()) }
        show()
        read()
    }

    private companion object {
        const val MOST = 6
        const val FEW = 3
        const val MOST_SHOWN = 2
    }
}
