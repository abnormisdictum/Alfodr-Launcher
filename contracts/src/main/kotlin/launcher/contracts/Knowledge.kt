package launcher.contracts

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Documents on this phone that belong together, and how many there are. */
data class DocumentCollection(val id: String, val name: String, val documents: Int = 0)

/** One document on this phone: what the list of a collection shows of it. A web page has an [address], and a text with pages has the number of [pages]. */
data class Document(val id: String, val collection: String, val title: String, val kind: DocumentKind, val at: Long, val address: String = "", val pages: Int = 0)

/** A [document] that is open, with its [text], where [PAGE_END] stands between two pages. */
data class OpenDocument(val document: Document, val text: String)

/** Where a [Document] came from: the person wrote it here, or added a text file, a PDF or a web page. */
enum class DocumentKind { NOTE, FILE, PDF, WEB }

/** What stands between two pages of a text: the old sign for a new sheet of paper. */
const val PAGE_END = '\u000C'

/** What came from the web [address] that the person gave: [bytes] of this [type], as the site says. */
class WebPage(val address: String, val type: String, val bytes: ByteArray)

/** What can be read in a file or web page. The [title] is empty when it has none. */
class Extract(val title: String, val text: String, val isPdf: Boolean = false)

/** All that comes from here, or null when that is more than [most] bytes. */
fun InputStream.atMost(most: Int): ByteArray? {
    val all = ByteArrayOutputStream()
    val piece = ByteArray(1 shl 16)
    while (true) {
        val more = read(piece)
        if (more < 0) return all.toByteArray()
        if (all.size() + more > most) return null
        all.write(piece, 0, more)
    }
}

/** A passage found in Knowledge, and the title of the document it is from, with the page if it has pages. [document] is that one's id if it is on this phone. */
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
