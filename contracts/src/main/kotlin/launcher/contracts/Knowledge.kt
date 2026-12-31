package launcher.contracts

/** Documents on this phone that belong together, and how many there are. */
data class DocumentCollection(val id: String, val name: String, val documents: Int = 0)

/** One document on this phone: what the list of a collection shows of it. */
data class Document(val id: String, val collection: String, val title: String, val kind: DocumentKind, val at: Long)

/** A [document] that is open, with its [text]. */
data class OpenDocument(val document: Document, val text: String)

/** Where a [Document] came from: the person wrote it here, or added a file. */
enum class DocumentKind { NOTE, FILE }

/** A passage found in Knowledge, and the title of the document it is from. [document] is that one's id if it is on this phone. */
data class Passage(val text: String, val source: String, val document: String = "")

/** A model that reads texts: it turns each into numbers that lie close together for texts that mean the same. */
interface Reader {
    suspend fun read(texts: List<String>): List<FloatArray>
}

/** What the search model called [model] made of some words: only what the same model read can be compared with it. */
class Meaning(val model: String, val numbers: FloatArray)

/** How many passages the search model has [read], [of] all there are, and what [problem] keeps it from the rest. */
data class Reading(val read: Int, val of: Int, val problem: String = "")

/** Knowledge as a source of tools, for [Agent.off]. */
const val KNOWLEDGE = "knowledge"

/** The collection with this [id] on this phone, for [Agent.off]. */
fun collectionHere(id: String) = "$KNOWLEDGE/phone/$id"

/** The collection called [name] on the server, for [Agent.off]. */
fun collectionOnServer(name: String) = "$KNOWLEDGE/server/$name"
