package launcher.timers

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import java.io.File
import launcher.contracts.RunningTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimersTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val timers = Timers(app)
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val notices = shadowOf(app.getSystemService(NotificationManager::class.java))

    private val tea = RunningTimer(200_000, 180, "Tea")
    private val pasta = RunningTimer(600_000, 540, "")

    private fun titles() = notices.allNotifications.map { it.extras.getString(Notification.EXTRA_TITLE) }

    /** As Android does when the time has come. */
    private fun ring(timer: RunningTimer) = TimerReceiver().onReceive(app, shadowOf(ringing(app, timer)).savedIntent)

    @Test fun `knows those that run, also after a restart`() {
        assertEquals(emptyList<RunningTimer>(), timers.latest(0))
        timers.start(pasta, 60_000)
        timers.start(tea, 60_000)
        assertEquals(listOf(tea, pasta), Timers(app).latest(100_000))
        assertEquals(listOf(pasta), timers.latest(300_000))
        assertEquals(listOf(600_000L, 200_000L), alarms.scheduledAlarms.map { it.triggerAtMs }.sortedDescending())
        assertEquals(listOf("Tea", "Timer"), titles().sortedBy { it })
    }

    @Test fun `knows the last one for a day after it ended`() {
        timers.start(tea, 0)
        timers.start(pasta, 0)
        assertEquals(listOf(pasta), timers.latest(700_000))
        assertEquals(emptyList<RunningTimer>(), timers.latest(600_000 + 24 * 60 * 60 * 1000L))
    }

    @Test fun `rings until it is stopped, and then stays quiet`() {
        timers.start(tea, 0)
        timers.start(pasta, 0)
        ring(tea)
        val loud = notices.allNotifications.single { it.channelId == "ringing" }
        assertTrue(loud.flags and Notification.FLAG_INSISTENT != 0)
        assertEquals("only what rings is meant", listOf(tea), timers.active(210_000))
        TimerReceiver().onReceive(app, shadowOf(loud.actions.single().actionIntent).savedIntent)
        assertEquals(listOf("Timer"), titles())
        assertEquals(listOf(pasta), timers.active(210_000))
    }

    @Test fun `never rings once stopped`() {
        timers.start(tea, 0)
        timers.stop(tea)
        assertEquals(0, alarms.scheduledAlarms.size)
        ring(tea)
        assertEquals(emptyList<String>(), titles())
    }

    @Test fun `brings back those that still run when the phone starts anew`() {
        timers.start(tea, 0)
        timers.start(pasta, 0)
        listOf(tea, pasta).forEach { app.getSystemService(AlarmManager::class.java).cancel(ringing(app, it)) }
        assertEquals(0, alarms.scheduledAlarms.size)
        Timers(app).restore(300_000)
        assertEquals(listOf(600_000L), alarms.scheduledAlarms.map { it.triggerAtMs })
    }

    @Test fun `takes a broken file for an empty one`() {
        timers.start(tea, 0)
        File(app.filesDir, "timers.json").writeText("[{")
        assertEquals(emptyList<RunningTimer>(), timers.latest(0))
        timers.start(pasta, 0)
        assertEquals(listOf(pasta), timers.latest(0))
    }
}
