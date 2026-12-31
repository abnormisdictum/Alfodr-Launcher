package launcher.knowledge

import java.io.File
import launcher.contracts.Document
import launcher.contracts.DocumentCollection
import launcher.contracts.DocumentKind
import launcher.contracts.Meaning
import launcher.contracts.Passage
import launcher.contracts.Problem
import launcher.contracts.Reading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36])
class KnowledgeTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "deep/knowledge") }
    private val knowledge by lazy { Knowledge(file, "libvec0.so") }

    private fun note(title: String, text: String, into: DocumentCollection, id: String = title, at: Long = 1) = Document(id, into.id, title, DocumentKind.NOTE, at).also { knowledge.keep(it, text) }

    private fun found(words: String, without: Set<String> = emptySet(), most: Int = 9) = knowledge.search(words, without, most).map(Passage::source)

    @Test fun `keeps documents in collections, also after a restart`() {
        val papers = knowledge.collect(" Household \n papers ")
        note("Meter readings", "Gas: 9 032", papers, at = 1)
        note("Boiler", "Serviced in May", papers, at = 2)
        val again = Knowledge(file, "libvec0.so")
        assertEquals(listOf(DocumentCollection(papers.id, "Household papers", 2)), again.collections())
        assertEquals(listOf("Boiler", "Meter readings"), again.documents(papers.id).map(Document::title))
        assertEquals("Gas: 9 032", again.open("Meter readings").text)
        assertThrows(Problem::class.java) { again.open("nothing") }
    }

    @Test fun `finds a passage by its words, in other forms and without accents, the best first`() {
        val papers = knowledge.collect("Papers")
        note("Washing machine receipt", "Bought on 14 March 2025.\n\nThe warranty is valid until 14 March 2027.", papers)
        note("Café list", "Crème brûlée at the café. No machine there.", papers)
        assertEquals("Washing machine receipt", found("When do the warranties of the washing machine end?").first())
        assertEquals(listOf("Café list"), found("creme BRULEE"))
        assertEquals(emptyList<String>(), found("where is the bicycle"))
        assertEquals(1, found("machine", most = 1).size)
        listOf("", " ?! ", "\"", "warranty\" OR text:*", "NEAR(a b)", "title : -x ^ + *").forEach { found(it) }
        assertEquals(emptyList<String>(), found(" ?! "))
    }

    @Test fun `leaves out collections`() {
        val one = knowledge.collect("One")
        val two = knowledge.collect("Two")
        note("A", "the key is under the mat", one)
        note("B", "the key is in the car", two)
        assertEquals(setOf("A", "B"), found("key").toSet())
        assertEquals(listOf("B"), found("key", setOf(one.id)))
        assertEquals(emptyList<String>(), found("key", setOf(one.id, two.id)))
    }

    @Test fun `a changed document is found by its new words only, and can move`() {
        val one = knowledge.collect("One")
        val two = knowledge.collect("Two")
        note("Old", "kangaroo", one, id = "x")
        note("New", "penguin", two, id = "x")
        assertEquals(emptyList<String>(), found("kangaroo old"))
        assertEquals(listOf("New"), found("penguin", setOf(one.id)))
        assertEquals(listOf(0, 1), knowledge.collections().map(DocumentCollection::documents))
        assertThrows(Problem::class.java) { note("New", " \n ", two, id = "x") }
        assertThrows(Problem::class.java) { note(" ", "words", two, id = "x") }
        assertEquals("a refused change changes nothing", "penguin", knowledge.open("x").text)
        knowledge.rename(two, "Animals")
        assertEquals(listOf("Animals", "One"), knowledge.collections().map(DocumentCollection::name))
    }

    @Test fun `nothing of what was deleted stays in the file`() {
        val one = knowledge.collect("One")
        val two = knowledge.collect("Two")
        note("A", "a zanzibarish secret", one)
        val gone = note("B", "a quetzalcoatlish secret", two)
        knowledge.drop(gone)
        assertEquals(listOf("A"), found("secret"))
        knowledge.drop(one)
        assertEquals(listOf(two.copy(documents = 0)), knowledge.collections())
        val left = file.readBytes().toString(Charsets.ISO_8859_1)
        for (word in listOf("zanzibar", "quetzalcoatl")) assertFalse(word, word in left)
    }

    @Test fun `a damaged database is told, and can be begun anew`() {
        file.parentFile!!.mkdirs()
        file.writeText("This is no database at all. ".repeat(100))
        assertTrue("begin anew" in assertThrows(Problem::class.java) { knowledge.collections() }.message)
        knowledge.clear()
        assertEquals(emptyList<DocumentCollection>(), knowledge.collections())
        note("A", "words", knowledge.collect("One"))
        knowledge.clear()
        assertEquals(emptyList<String>(), found("words"))
    }

    @Test fun `cuts long texts into passages between words and loses nothing`() {
        val text = (1..900).joinToString(" ") { "word$it" } + "\n\nA last paragraph.\n" + "x".repeat(2_500) + "😀".repeat(600)
        val passages = passagesOf(text)
        assertTrue(passages.all { it.length in 1..1_000 })
        assertEquals(text.filterNot(Char::isWhitespace), passages.joinToString("").filterNot(Char::isWhitespace))
        assertTrue(passages.none { it.first().isLowSurrogate() || it.last().isHighSurrogate() })
        assertEquals(listOf("a\nb\n\nc"), passagesOf("a\r\nb\n\nc\n"))
        assertEquals(listOf("a".repeat(600), "b".repeat(300)), passagesOf("a".repeat(600) + "\n\n" + "b".repeat(300)))
    }

    /** Has a model of three words read everything: each is a direction of its own. */
    private fun read(model: String = "toy", numbers: (String) -> FloatArray = ::toy) = generateSequence { knowledge.unread(model, 2).ifEmpty { null } }.forEach { some -> some.forEach { knowledge.understand(it, Meaning(model, numbers(it.toRead))) } }

    private fun toy(text: String) = floatArrayOf(if ("warranty" in text) 1f else 0f, if ("rent" in text) 1f else 0f, 0.01f)

    private fun near(vararg numbers: Float, words: String = "", without: Set<String> = emptySet(), model: String = "toy") = knowledge.search(words, without, 9, Meaning(model, numbers)).map(Passage::source)

    @Test fun `finds by meaning, with SQLite's add-on`() {
        assertTrue(knowledge.useAddOn(true))
        val papers = knowledge.collect("Papers")
        val flat = knowledge.collect("Flat")
        note("Washer", "The warranty is five years", papers)
        note("Lease", "The rent is 900", flat)
        assertEquals(Reading(0, 2), knowledge.reading("toy"))
        read()
        assertEquals(Reading(2, 2), knowledge.reading("toy"))
        assertEquals(listOf("Washer", "Lease"), near(1f, 0.1f, 0f, words = "guarantee"))
        assertEquals("what the words say counts too", listOf("Lease", "Washer"), near(1f, 0.9f, 0f, words = "rent"))
        assertEquals(listOf("Lease"), near(1f, 0.1f, 0f, without = setOf(papers.id)))
        assertEquals("another model's numbers can't be compared", emptyList<String>(), near(1f, 0f, 0f, model = "other"))
        assertEquals("nor can numbers of another length", emptyList<String>(), near(1f, 0f))
    }

    @Test fun `leaves out what is too far from the question, for a model that it knows`() {
        knowledge.useAddOn(true)
        val papers = knowledge.collect("Papers")
        note("Washer", "The warranty is five years", papers)
        note("Lease", "The rent is 900", papers)
        val model = "Granite Embedding 97M, 115 bytes"
        read(model)
        assertEquals(listOf("Washer"), near(1f, 0.1f, 0f, model = model))
        assertEquals("title: A | text: b", mannerOf("embeddinggemma-300m on the server").passage("A", "b"))
        assertTrue(questionFor("Qwen3 Embedding 0.6B, 9 bytes", "rent").endsWith("\nQuery:rent"))
        assertEquals("rent", questionFor(model, "rent"))
    }

    @Test fun `what a document meant goes with it, also while the add-on is off`() {
        knowledge.useAddOn(true)
        val papers = knowledge.collect("Papers")
        val washer = note("Washer", "The warranty is five years", papers)
        read()
        knowledge.useAddOn(false)
        assertEquals("without the add-on, only words count", emptyList<String>(), near(1f, 0f, 0f, words = "guarantee"))
        val old = knowledge.unread("other", 9).single()
        note("Washer", "The rent is 900", papers)
        knowledge.understand(old, Meaning("toy", toy(old.toRead)))
        assertEquals("a text that changed meanwhile isn't mixed up", Reading(0, 1), knowledge.reading("toy"))
        read()
        knowledge.drop(washer)
        assertEquals(Reading(0, 0), knowledge.reading("toy"))
        note("Washer", "The warranty is five years", papers)
        read()
        knowledge.forgetMeanings()
        assertEquals(Reading(0, 1), knowledge.reading("toy"))
        read()
        knowledge.drop(papers)
        assertEquals(Reading(0, 0), knowledge.reading("toy"))
    }

    @Test fun `an add-on that doesn't work leaves the search by words`() {
        val without = Knowledge(file, "libnothing.so")
        val papers = without.collect("Papers")
        without.keep(Document("a", papers.id, "Lease", DocumentKind.NOTE, 1), "The rent is 900")
        assertFalse(without.useAddOn(true))
        assertEquals(listOf("Lease"), without.search("rent", emptySet(), 9, Meaning("toy", floatArrayOf(1f))).map(Passage::source))
    }

    @Test fun `opens the documents of 0_2_22`() {
        file.parentFile!!.mkdirs()
        val papers = knowledge.collect("Papers")
        note("Lease", "The rent is 900", papers)
        Database(file).run { listOf("DROP TABLE meanings", "DROP TABLE places", "ALTER TABLE documents DROP COLUMN address", "ALTER TABLE documents DROP COLUMN pages", "PRAGMA user_version = 1").forEach { change(it) }; close() }
        val again = Knowledge(file, "libvec0.so")
        assertEquals(Reading(0, 1), again.reading("toy"))
        assertEquals(listOf("Lease"), again.search("rent", emptySet(), 9).map(Passage::source))
    }

    @Test fun `opens the documents of 0_2_23, and their meanings`() {
        knowledge.useAddOn(true)
        note("Lease", "The rent is 900", knowledge.collect("Papers"))
        read()
        Database(file).run { listOf("DROP TABLE places", "ALTER TABLE documents DROP COLUMN address", "ALTER TABLE documents DROP COLUMN pages", "PRAGMA user_version = 2").forEach { change(it) }; close() }
        val again = Knowledge(file, "libvec0.so")
        assertEquals(Reading(1, 1), again.reading("toy"))
        assertEquals("", again.open("Lease").document.address)
    }

    @Test fun `tells the page that something is on, and where a web page came from`() {
        val papers = knowledge.collect("Papers")
        val receipt = Document("r", papers.id, "Receipt", DocumentKind.PDF, 1)
        knowledge.keep(receipt, "Bought on 14 March\u000C\u000CWarranty of five years")
        val web = Document("w", papers.id, "Boiler", DocumentKind.WEB, 2, "https://boiler.example/manual")
        knowledge.keep(web, "Press reset")
        assertEquals(listOf("Receipt, page 3"), found("warranty"))
        assertEquals(listOf("Receipt, page 1"), found("march"))
        assertEquals(listOf("Boiler"), found("reset"))
        assertEquals(listOf(web, receipt.copy(pages = 3)), knowledge.documents(papers.id))
        knowledge.keep(receipt, "Warranty of two years")
        assertEquals("a new text has new places", listOf("Receipt"), found("warranty"))
        assertEquals(1, knowledge.open("r").document.pages)
    }

    @Test fun `finds quickly among many documents`() {
        knowledge.useAddOn(true)
        val papers = knowledge.collect("Papers")
        knowledge.keep(Document("a", papers.id, "Long", DocumentKind.NOTE, 1), (1..3_000).joinToString("\n\n") { "Line $it " + "word ".repeat(110) })
        val some = java.util.Random(1)
        read { FloatArray(384) { some.nextFloat() - 0.5f } }
        val start = System.nanoTime()
        near(*FloatArray(384) { 1f }, words = "nothing")
        val took = (System.nanoTime() - start) / 1_000_000
        println("${knowledge.reading("toy").of} passages compared in $took ms")
        assertTrue("$took ms", took < 1_000)
    }
}
