package launcher.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import launcher.contracts.Pause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The launcher says "What shall I do?" for some time. Each piece of sound is a number for who is heard in it. */
class OverhearingTest {
    private var speaks = true
    private val here = CoroutineScope(UnconfinedTestDispatcher())
    private val own = "What shall I do today, Sam?"
    private val ear = Overhearing(own, here, { Take(Pause.NORMAL, here, PATIENCE) { text(it) } }, { text(it) }, { speaks }, { speaks = false })

    private fun text(sound: FloatArray): String = listOfNotNull(own.takeIf { sound.any { it == ITS_OWN } }, "Decline with a message, I am late.".takeIf { sound.count { it == PERSON } >= 5 }).joinToString(" ")

    /** Goes on for [times] pieces, or until it is over: then false. */
    private suspend fun hear(who: Float, times: Int): Boolean = (1..times).all { ear.add(floatArrayOf(who), speaking = who != NOBODY) }

    @Test fun `stops speaking when the person talks, and hears them to the end`() = runTest {
        assertTrue(hear(NOBODY, 10))
        assertTrue(hear(PERSON, 15))
        assertFalse("it went quiet", speaks)
        assertTrue(hear(PERSON, 20))
        assertFalse(hear(NOBODY, 20))
        assertEquals("Decline with a message, I am late.", ear.text)
    }

    @Test fun `isn't interrupted by its own voice, and then waits for the person`() = runTest {
        assertTrue(hear(ITS_OWN, 70))
        assertTrue(speaks)
        speaks = false
        assertTrue("the end of its voice isn't an answer", hear(NOBODY, 20))
        assertTrue(hear(PERSON, 6))
        assertFalse(hear(NOBODY, 20))
        assertEquals("Decline with a message, I am late.", ear.text)
    }

    @Test fun `patience begins with its last word`() = runTest {
        assertTrue(hear(NOBODY, 200))
        speaks = false
        assertTrue(hear(NOBODY, PATIENCE * 10 - 1))
        assertFalse(hear(NOBODY, 1))
        assertNull(ear.text)
    }

    @Test fun `short words count while it speaks`() = runTest {
        assertTrue(hear(PERSON, 6))
        assertFalse(hear(NOBODY, 20))
        assertEquals("Decline with a message, I am late.", ear.text)
    }

    private companion object {
        const val PATIENCE = 6
        const val NOBODY = 0f
        const val ITS_OWN = 1f
        const val PERSON = 2f
    }
}
