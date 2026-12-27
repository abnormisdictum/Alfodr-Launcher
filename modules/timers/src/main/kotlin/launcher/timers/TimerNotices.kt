package launcher.timers

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import launcher.contracts.RunningTimer

/** Shows a running timer as a notification that counts down, and one that is over as a notification that rings. Both can be stopped there. */
internal class TimerNotices(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun running(timer: RunningTimer) {
        manager.createNotificationChannel(NotificationChannel(RUNNING, context.getString(R.string.running_channel), NotificationManager.IMPORTANCE_LOW))
        show(timer, notice(timer, RUNNING).setUsesChronometer(true).setChronometerCountDown(true).setWhen(timer.ends).setShowWhen(true).build())
    }

    /** Rings like an alarm, over and over until it is stopped, for ten minutes at most. */
    fun ringing(timer: RunningTimer) {
        val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        manager.createNotificationChannel(NotificationChannel(RINGING, context.getString(R.string.ringing_channel), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), sound)
            enableVibration(true)
        })
        show(timer, notice(timer, RINGING).setContentText(context.getString(R.string.over)).setTimeoutAfter(RINGS_MS).build().apply { flags = flags or Notification.FLAG_INSISTENT })
    }

    fun remove(timer: RunningTimer) = manager.cancel(TAG, timer.number())

    private fun notice(timer: RunningTimer, channel: String) = Notification.Builder(context, channel).setSmallIcon(R.drawable.timer)
        .setContentTitle(timer.label.ifEmpty { context.getString(R.string.timer) }).setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
        .addAction(Notification.Action.Builder(null, context.getString(R.string.stop), stopping(context, timer)).build())

    private fun show(timer: RunningTimer, notice: Notification) = manager.notify(TAG, timer.number(), notice)

    companion object {
        const val RINGS_MS = 10 * 60_000L
        private const val TAG = "timer"
        private const val RUNNING = "timers"
        private const val RINGING = "ringing"
    }
}
