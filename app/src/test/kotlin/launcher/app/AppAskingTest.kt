package launcher.app

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import launcher.contracts.AppAnswer
import launcher.contracts.AppQuestion
import launcher.contracts.Problem
import launcher.contracts.Said
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppAskingTest {
    private val question = AppQuestion("3f0c5a52-7f0e-4a51-9a53-0a4b0c3f7b11", "Delete “Sam Okafor”?")
    private val given = mutableListOf<Pair<String, Said>>()
    private val noted = mutableListOf<String>()

    private fun asking(ask: suspend (AppQuestion) -> Boolean) = AppAsking({ question }, ask, { to, said -> given += to.code to said; AppAnswer("$said") }, noted::add)

    @Test fun `gives a yes or a no back once, under the code of the question`() = runTest {
        assertEquals("YES", asking { true }.run().text)
        assertEquals("after a no, every app's answer reads the same", "OK, I won't.", asking { false }.run().text)
        assertEquals(listOf(question.code to Said.YES, question.code to Said.NO), given)
        assertEquals(listOf("3f0c5a52: the person said yes", "3f0c5a52: the person said no"), noted)
    }

    @Test fun `asks nobody when the app has no question`() = runTest {
        assertEquals("Done", AppAsking({ AppAnswer("Done") }, { error("asked") }, { _, _ -> error("answered") }, noted::add).run().text)
    }

    @Test fun `silence is no yes, and ends before the code does`() = runTest {
        assertEquals("NOTHING", asking { awaitCancellation() }.run().text)
        assertTrue(testScheduler.currentTime < 5 * 60_000)
    }

    @Test fun `tells the app also when the person ends the request`() = runTest {
        val request = launch { asking { awaitCancellation() }.run() }
        runCurrent()
        request.cancel()
        request.join()
        assertEquals(listOf(question.code to Said.NOTHING), given)
    }

    @Test fun `a fault while asking is no yes`() = runTest {
        val wrong = runCatching { asking { throw Problem("No screen") }.run() }.exceptionOrNull()
        assertEquals("No screen", wrong?.message)
        assertEquals(Said.NOTHING, given.single().second)
        assertFalse(noted.any { "Okafor" in it })
    }
}
