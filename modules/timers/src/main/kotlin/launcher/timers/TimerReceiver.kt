package launcher.timers

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File
import launcher.contracts.RunningTimer

/** Is called by Android when a timer ends, and when the person presses Stop, also while the launcher itself isn't running. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = TimerFile(File(context.filesDir, "timers.json")).all().find { it.ends == intent.getLongExtra(ENDS, 0) } ?: return
        if (intent.action == RING) TimerNotices(context).ringing(timer) else Timers(context).stop(timer)
    }
}

private const val RING = "ring"
private const val STOP = "stop"
private const val ENDS = "ends"

/** Tells the timers apart, wherever Android wants a number. */
internal fun RunningTimer.number() = ends.toInt()

internal fun ringing(context: Context, timer: RunningTimer) = telling(context, timer, RING)

internal fun stopping(context: Context, timer: RunningTimer) = telling(context, timer, STOP)

private fun telling(context: Context, timer: RunningTimer, what: String): PendingIntent =
    PendingIntent.getBroadcast(context, timer.number(), Intent(context, TimerReceiver::class.java).setAction(what).putExtra(ENDS, timer.ends), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
