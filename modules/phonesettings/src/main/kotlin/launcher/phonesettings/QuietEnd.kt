package launcher.phonesettings

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Android wakes this when the launcher's quiet mode was only for a time. */
class QuietEnd : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (notifications.isNotificationPolicyAccessGranted) notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }
}
