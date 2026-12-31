package launcher.knowledge

import java.io.File
import launcher.contracts.Document
import launcher.contracts.DocumentCollection
import launcher.contracts.DocumentKind
import launcher.contracts.Passage
import launcher.contracts.Problem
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
    private val knowledge by lazy { Knowledge(file) }

    private fun note(title: String, text: String, into: DocumentCollection, id: String = title, at: Long = 1) = Document(id, into.id, title, DocumentKind.NOTE, at).also { knowledge.keep(it, text) }

    private fun found(words: String, without: Set<String> = emptySet(), most: Int = 9) = knowledge.search(words, without, most).map(Passage::source)

    @Test fun `keeps documents in collections, also after a restart`() {
        val papers = knowledge.collect(" Household \n papers ")
        note("Meter readings", "Gas: 9 032", papers, at = 1)
        note("Boiler", "Serviced in May", papers, at = 2)
        val again = Knowledge(file)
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
}
