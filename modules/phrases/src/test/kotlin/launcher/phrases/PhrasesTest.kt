package launcher.phrases

import launcher.contracts.Blank
import launcher.contracts.Command
import launcher.contracts.Meant
import launcher.contracts.Phrase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhrasesTest {
    private val phrases = Phrases()
    private val originals = phrases.all(emptyMap())
    private val movieTime = Phrase(Command.VOLUME, "movie time", mapOf(Blank.NUMBER to "20"))

    private fun wrong(command: Command, words: String, vararg fixed: Pair<Blank, String>) = phrases.wrongWith(Phrase(command, words, mapOf(*fixed)), originals)

    @Test fun `nothing is wrong with the phrases it comes with`() = originals.forEach { assertEquals(it.words, "", phrases.wrongWith(it, originals - it)) }

    @Test fun `every command has phrases`() = Command.entries.forEach { assertTrue(it.name, phrases.originals(it).isNotEmpty()) }

    @Test fun `a phrase of one's own has a value that is always the same`() {
        assertEquals("", phrases.wrongWith(movieTime, originals))
        assertEquals(Meant(Command.VOLUME, mapOf(Blank.NUMBER to "20")), phrases.meanings("Movie time, please!", listOf(movieTime)).single())
    }

    @Test fun `changed commands have only the person's phrases`() {
        val mine = Phrase(Command.CALL, "get me [person]")
        val all = phrases.all(mapOf(Command.CALL to listOf(mine), Command.PLAY to emptyList()))
        assertEquals(listOf(mine), all.filter { it.command == Command.CALL })
        assertTrue(all.none { it.command == Command.PLAY })
        assertEquals(Meant(Command.CALL, mapOf(Blank.PERSON to "Sam")), phrases.meanings("please get me Sam", all).first())
        assertTrue(phrases.meanings("call Sam", all).none { it.command == Command.CALL })
    }

    @Test fun `says what is wrong with a phrase`() {
        listOf(wrong(Command.CALL, "get me"), wrong(Command.CALL, "[person]"), wrong(Command.CALL, "get the [persn]"), wrong(Command.CALL, "get [person"), wrong(Command.CALL, "get [app]"), wrong(Command.CALL, "get [person] or [person]"),
            wrong(Command.TEXT, "write [person] [message]"), wrong(Command.CALL, "please CALL the [person]"), wrong(Command.VOLUME, "movie time"), wrong(Command.VOLUME, "")).forEach { assertNotEquals("", it) }
        assertEquals("", wrong(Command.CALL, "get me [person]"))
    }

    @Test fun `what someone types is never read as a pattern`() {
        assertEquals(emptyList<Meant>(), phrases.meanings("get for me Sam", listOf(Phrase(Command.CALL, "get.*me [person]"))).toList())
        assertEquals(emptyList<Meant>(), phrases.meanings("call ".repeat(1000), originals).toList())
    }
}
