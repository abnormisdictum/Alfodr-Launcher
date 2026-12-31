package launcher.memory

import java.io.File
import java.security.GeneralSecurityException
import launcher.contracts.Note
import launcher.contracts.Problem
import launcher.contracts.Source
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
class MemoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "deep/memory") }
    private val old by lazy { File(folder.root, "memory.md") }
    private var opens = true
    private val memory by lazy { memory() }

    private fun memory() = Memory(file, old, { it.reversed() }) { if (opens) it.reversed() else throw GeneralSecurityException("no key") }

    private fun texts(of: Memory = memory) = of.notes().map(Note::text)

    private fun learn(text: String) = memory.learn(text, Source.ASKED, 5)

    @Test fun `is empty at first, and keeps what it learns through a restart, encrypted`() {
        assertEquals(emptyList<Note>(), memory.notes())
        val note = learn("Boiler service\nby 14 February")
        assertEquals("Boiler service by 14 February", note.text)
        assertEquals(listOf(note), memory().notes())
        assertFalse("Boiler" in file.readText())
    }

    @Test fun `learns nothing twice`() {
        val note = memory.keep(learn("Likes tea").copy(onlyFor = "2"))
        assertEquals(note, learn("- Likes  tea"))
        assertEquals(listOf(note), memory.notes())
    }

    @Test fun `changes a note, tells what it was before, and forgets it`() {
        val note = learn("Bins go out on Tuesday")
        val changed = memory.keep(note.copy(text = "Bins go out on Wednesday"))
        assertEquals("Bins go out on Tuesday", changed.before)
        assertEquals(listOf(changed), memory.notes())
        assertThrows(Problem::class.java) { memory.keep(note.copy(text = "  ")) }
        memory.forget(changed)
        assertEquals(emptyList<Note>(), memory.notes())
    }

    @Test fun `refuses more than fits, but lets a full memory shrink`() {
        val note = learn("x".repeat(16 * 1024 - 10))
        assertThrows(Problem::class.java) { learn("something more") }
        memory.keep(note.copy(text = "short"))
        learn("something more")
        assertEquals(listOf("short", "something more"), texts())
    }

    @Test fun `takes over what was remembered before, and once what only the server had`() {
        old.writeText("# About me\n- Likes tea\n\n* Has a dog\n")
        assertEquals(listOf("# About me", "Likes tea", "Has a dog"), texts())
        assertFalse("the readable copy is gone", old.exists())
        assertTrue(memory().waitsForServer())
        memory.forget(memory.notes().first { it.text == "Has a dog" })
        memory.takeOver("- Likes tea\n- Has a dog\n- Plays chess", 9)
        assertEquals("what was forgotten meanwhile doesn't come back", listOf("# About me", "Likes tea", "Plays chess"), texts())
        assertFalse(memory.waitsForServer())
    }

    @Test fun `puts both sides together the first time, and then follows changes on either side`() {
        learn("Likes tea")
        val whole = memory.merge("# Notes\n\n- Has a dog", "p", 9)
        assertEquals("# Notes\n\n- Has a dog\n- Likes tea", whole)
        memory.sent(whole)
        // The server forgets the dog and learns of chess, while the phone forgets tea and learns of a car.
        memory.forget(memory.notes().first { it.text == "Likes tea" })
        learn("Has a car")
        val next = memory.merge("# Notes\n\n- Likes tea\n- Plays chess", "p", 9)
        assertEquals(setOf("# Notes", "Plays chess", "Has a car"), texts().toSet())
        assertEquals("# Notes\n\n- Plays chess\n- Has a car", next)
    }

    @Test fun `a merge that didn't reach the server is made up for`() {
        learn("Likes tea")
        memory.merge("- Has a dog", "p", 9)
        assertEquals("- Has a dog\n- Likes tea", memory.merge("- Has a dog", "p", 9))
        assertEquals(setOf("Likes tea", "Has a dog"), texts().toSet())
    }

    @Test fun `an empty or another project makes the phone forget nothing`() {
        learn("Likes tea")
        memory.sent(memory.merge("", "p", 9))
        assertEquals("- Likes tea", memory.merge("", "p", 9))
        assertEquals("- Has a dog\n- Likes tea", memory.merge("- Has a dog", "q", 9))
        assertEquals(setOf("Likes tea", "Has a dog"), texts().toSet())
    }

    @Test fun `what only one agent may know never goes to the server`() {
        val note = learn("Is planning a surprise")
        memory.sent(memory.merge("", "p", 9))
        memory.keep(note.copy(onlyFor = "2"))
        assertEquals("", memory.merge("- Is planning a surprise", "p", 9))
        assertEquals(listOf("Is planning a surprise"), texts())
    }

    @Test fun `forgetting everything reaches the server too`() {
        learn("Likes tea")
        memory.sent(memory.merge("- Has a dog", "p", 9))
        memory.clear()
        assertEquals("", memory.merge("- Has a dog\n- Likes tea", "p", 9))
        assertEquals(emptyList<Note>(), memory.notes())
    }

    @Test fun `a memory that can't be read is never overwritten by itself, and can be started anew`() {
        learn("Likes tea")
        opens = false
        assertThrows(Problem::class.java) { memory.notes() }
        assertThrows(Problem::class.java) { learn("Has a dog") }
        opens = true
        assertEquals(listOf("Likes tea"), texts())
        file.writeText("damaged")
        assertThrows(Problem::class.java) { memory.notes() }
        memory.clear()
        assertEquals(emptyList<Note>(), memory.notes())
    }
}
