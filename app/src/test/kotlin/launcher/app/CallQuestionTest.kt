package launcher.app

import kotlinx.coroutines.runBlocking
import launcher.contracts.CallAnswer
import launcher.contracts.Caller
import launcher.contracts.HeardAnswer
import launcher.contracts.Ringing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class CallQuestionTest {
    private val ringing = Ringing(Caller("door", "c1", "Sam", "", true), CallAnswer.entries)

    /** What the launcher says and does, in its order. */
    private val done = mutableListOf<String>()
    private val noted = mutableListOf<String>()

    private fun ask(vararg heard: String?, about: Ringing = ringing, hears: Boolean = true) = runBlocking {
        val left = heard.toMutableList()
        CallQuestion({ done += it }, { done += "listens"; left.removeAt(0) }, { done += "pauses" }, noted::add).ask(about, hears)
    }

    @Test fun `takes the message along that was said in the same breath`() {
        assertEquals(HeardAnswer(CallAnswer.DECLINE_AND_WRITE, "I will call you right back."), ask("Decline with a message, I will call you right back."))
        assertEquals(listOf("pauses", "Sam is calling. Pick up, decline, or decline with a message?", "pauses", "listens"), done)
        assertFalse("the log never has the words", noted.any { "call you" in it })
    }

    @Test fun `says when it didn't understand, and asks once more`() {
        assertEquals(HeardAnswer(CallAnswer.DECLINE), ask("I will call you right back", "Decline"))
        assertEquals("I didn't understand that. Pick up, decline, or decline with a message?", done[5])
        assertEquals("An answer to a call was heard, but not understood", noted.first())
    }

    @Test fun `gives up after the second time, and says so`() {
        assertNull(ask("Hm", "What"))
        assertEquals("I didn't understand that. Please tap your answer.", done.last())
    }

    @Test fun `takes only an answer that is possible now`() =
        assertEquals(HeardAnswer(CallAnswer.PICK_UP), ask("Decline with a message", "Pick up", about = ringing.copy(answers = listOf(CallAnswer.PICK_UP, CallAnswer.DECLINE))))

    @Test fun `silence is no answer, and is not asked about`() {
        assertNull(ask(null))
        assertEquals("listens", done.last())
    }

    @Test fun `doesn't listen when it may not`() {
        assertNull(ask(hears = false))
        assertEquals(listOf("pauses", "Sam is calling."), done)
    }
}
