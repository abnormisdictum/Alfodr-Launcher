package launcher.app

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AskingTest {
    private val said = mutableListOf<String>()
    private val asked = mutableListOf<Pair<String, String>>()

    private fun asking(listen: suspend (Boolean) -> String?) = Asking({ said += it; delay(5_000) }, listen) { heard, own -> asked += heard to own; heard == "yes" }

    @Test fun `a yes counts before the question is read to the end`() = runTest {
        asking { delay(1_000); "yes" }.ask("Call Dad?", atOnce = true)
        assertEquals(1_000, currentTime)
        assertEquals(listOf("yes" to "Call Dad?"), asked)
    }

    @Test fun `a choice is only heard after it was read`() = runTest {
        asking { speaking -> assertEquals(false, speaking); delay(1_000); "yes" }.ask("Which Sam?", atOnce = false)
        assertEquals(6_000, currentTime)
        assertEquals(listOf("yes" to ""), asked)
    }

    @Test fun `what it hears of itself takes no try, and later it asks twice more`() = runTest {
        asking { speaking -> if (speaking) { delay(3_000); "call dad" } else null }.ask("Call Dad?", atOnce = true)
        assertEquals(listOf("Call Dad?") + List(2) { "Sorry, I didn't catch that. Say it again, or tap." }, said)
    }
}
