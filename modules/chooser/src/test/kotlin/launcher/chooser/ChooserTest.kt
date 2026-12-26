package launcher.chooser

import launcher.contracts.Option
import launcher.contracts.Pick
import org.junit.Assert.assertEquals
import org.junit.Test

class ChooserTest {
    private val work = Option("1", "Work")
    private val home = Option("2", "Home Telia")
    private val trip = Option("3", "Home Orange")
    private val sims = listOf(work, home, trip)
    private val chooser = Chooser()

    @Test fun `what was said comes first`() {
        assertEquals(Pick.One(work), chooser.pick(sims, said = "my work SIM", kept = "2", usual = "3"))
        assertEquals(Pick.One(trip), chooser.pick(sims, said = "orange"))
        assertEquals(Pick.NotThere, chooser.pick(sims, said = "Vodafone", kept = "2"))
    }

    @Test fun `then what was kept, then what is usual`() {
        assertEquals(Pick.One(home), chooser.pick(sims, kept = "2", usual = "3"))
        assertEquals(Pick.One(trip), chooser.pick(sims, kept = "gone", usual = "3"))
        assertEquals(Pick.One(home), chooser.pick(sims, said = "home", kept = "2"))
    }

    @Test fun `or else it asks, only about those that fit`() {
        assertEquals(Pick.Ask(sims), chooser.pick(sims))
        assertEquals(Pick.Ask(listOf(home, trip)), chooser.pick(sims, said = "home", usual = "1"))
        assertEquals(Pick.One(work), chooser.pick(listOf(work)))
        assertEquals(Pick.NotThere, chooser.pick(emptyList()))
    }
}
