package launcher.clock

import android.app.AlarmManager
import android.content.Context

/** Tells about the phone's alarms. Android shows other apps only the next one. */
class Clock(private val context: Context) {
    /** When the next alarm rings (milliseconds), or null when none is set. */
    fun nextAlarm(): Long? = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
}
