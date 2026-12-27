package launcher.timers

import android.app.AlarmManager
import android.content.Context
import java.io.File
import launcher.contracts.Problem
import launcher.contracts.RunningTimer

/** Runs the launcher's own timers. Android lets no app stop or see the running timers of a clock app. */
class Timers(private val context: Context) {
    private val kept = TimerFile(File(context.filesDir, "timers.json"))
    private val notices = TimerNotices(context)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /** Starts [timer], and forgets those that ended more than a day before [now]. */
    fun start(timer: RunningTimer, now: Long) {
        ringAtItsEnd(timer)
        kept.change { all -> all.filter { it.ends > now - DAY_MS } + timer }
        notices.running(timer)
    }

    /** Stops [timer], whether it runs or rings. */
    fun stop(timer: RunningTimer) {
        alarms.cancel(ringing(context, timer))
        kept.change { it - timer }
        notices.remove(timer)
    }

    /** Brings back those that still run at [now]: Android forgets them when the phone starts anew. */
    fun restore(now: Long) = kept.all().filter { it.ends > now }.forEach { ringAtItsEnd(it); notices.running(it) }

    /** The timers that ring at [now], or else those that run, the first to end first. */
    fun active(now: Long): List<RunningTimer> {
        val some = kept.all().filter { it.ends > now - TimerNotices.RINGS_MS }.sortedBy(RunningTimer::ends)
        return some.filter { it.ends <= now }.ifEmpty { some }
    }

    /** The timers that still run at [now], the first to end first; when none does, the one that ended last. */
    fun latest(now: Long): List<RunningTimer> {
        val some = kept.all().filter { it.ends > now - DAY_MS }.sortedBy(RunningTimer::ends)
        return some.filter { it.ends > now }.ifEmpty { some.takeLast(1) }
    }

    private fun ringAtItsEnd(timer: RunningTimer) = try {
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timer.ends, ringing(context, timer))
    } catch (_: SecurityException) {
        throw Problem("Android doesn't let the launcher ring on time. Allow “Alarms & reminders” for it in Android's settings.")
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
