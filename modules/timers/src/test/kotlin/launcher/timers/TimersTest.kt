package launcher.timers

import java.io.File
import launcher.contracts.RunningTimer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TimersTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "deep/timers.json") }
    private val timers by lazy { Timers(file) }

    private val tea = RunningTimer(200_000, 180, "Tea")
    private val pasta = RunningTimer(600_000, 540, "")

    @Test fun `knows those that run, also after a restart`() {
        assertEquals(emptyList<RunningTimer>(), timers.latest(0))
        timers.add(pasta, 60_000)
        timers.add(tea, 60_000)
        assertEquals(listOf(tea, pasta), Timers(file).latest(100_000))
        assertEquals(listOf(pasta), timers.latest(300_000))
    }

    @Test fun `knows the last one for a day after it ended`() {
        timers.add(tea, 0)
        timers.add(pasta, 0)
        assertEquals(listOf(pasta), timers.latest(700_000))
        assertEquals(emptyList<RunningTimer>(), timers.latest(600_000 + 24 * 60 * 60 * 1000L))
    }

    @Test fun `takes a broken file for an empty one`() {
        timers.add(tea, 0)
        file.writeText("[{")
        assertEquals(emptyList<RunningTimer>(), timers.latest(0))
        timers.add(pasta, 0)
        assertEquals(listOf(pasta), timers.latest(0))
    }
}
