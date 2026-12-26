package launcher.notifications

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.Alert
import launcher.contracts.Problem

/** Reads, answers and clears the notifications that wait on the phone, only when asked to. */
class Notifications(private val context: Context) {

    /** What waits, the newest first. */
    suspend fun waiting(): List<Alert> = listener().activeNotifications.orEmpty().filter(::isMessage).map(::alert).filter { it.text.isNotEmpty() }.sortedByDescending { it.at }

    /** Hands [text] to the app that showed [alert], through its own reply box. */
    suspend fun reply(alert: Alert, text: String) {
        val action = replyBox(shown(alert)) ?: throw Problem("The message from ${alert.from} can't be replied to.")
        val filled = Intent().also { RemoteInput.addResultsToIntent(action.remoteInputs, it, Bundle().apply { action.remoteInputs.filter(RemoteInput::getAllowFreeFormInput).forEach { box -> putCharSequence(box.resultKey, text) } }) }
        send(alert) { action.actionIntent.send(context, 0, filled) }
    }

    /** Presses the [button] of [alert]. */
    suspend fun press(alert: Alert, button: String) {
        val action = buttons(shown(alert)).find { it.title.toString() == button } ?: throw Problem("The notification from ${alert.from} has no such button.")
        send(alert) { action.actionIntent.send(context, 0, null, null, null, null, mayOpen()) }
    }

    /** Does what a tap on [alert] does. */
    suspend fun open(alert: Alert) {
        val tap = shown(alert).notification.contentIntent ?: throw Problem("The notification from ${alert.from} opens nothing.")
        send(alert) { tap.send(context, 0, null, null, null, null, mayOpen()) }
    }

    suspend fun snooze(alert: Alert, minutes: Int) = listener().snoozeNotification(shown(alert).key, minutes * 60_000L)

    /** [alert] as Android has it now. When a new message has changed it, a yes to the old one counts no more. */
    private suspend fun shown(alert: Alert): StatusBarNotification = listener().activeNotifications.orEmpty().find { it.key == alert.key && alert(it).copy(at = 0) == alert.copy(at = 0) }
        ?: throw Problem("The notification from ${alert.from} is gone, or something new has come. Look again.")

    private fun send(alert: Alert, sending: () -> Unit) = try {
        sending()
    } catch (gone: PendingIntent.CanceledException) {
        throw Problem("${alert.app} didn't take it.", cause = gone)
    }

    /** Android 14 lets another app's page open only when the sender says that it may. */
    @Suppress("DEPRECATION") // the replacement is only in Android 16 and newer
    private fun mayOpen(): Bundle? = if (Build.VERSION.SDK_INT < 34) null
    else ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()

    /** The buttons without a reply box, but those that Android itself marks as deleting, or that ask for the lock screen's code. */
    private fun buttons(shown: StatusBarNotification): List<Notification.Action> = shown.notification.actions.orEmpty().filter { button ->
        button.remoteInputs.isNullOrEmpty() && button.semanticAction != Notification.Action.SEMANTIC_ACTION_DELETE && (Build.VERSION.SDK_INT < 31 || !button.isAuthenticationRequired)
    }

    /** Takes [alerts] away, as a swipe does. */
    suspend fun clear(alerts: List<Alert>) = listener().let { open -> alerts.forEach { open.cancelNotification(it.key) } }

    /** Android opens the door shortly after the person allows it, or after the launcher was restarted. */
    private suspend fun listener(): Listener {
        if (Listener.open.value == null) NotificationListenerService.requestRebind(ComponentName(context, Listener::class.java))
        return withTimeoutOrNull(MOST_WAIT_MS) { Listener.open.filterNotNull().first() } ?: throw Problem("Android hasn't let the launcher see your notifications yet. Try again in a moment.")
    }

    /** Leaves out the launcher's own, what an app keeps showing (such as music), and headings of groups. */
    private fun isMessage(shown: StatusBarNotification) = shown.packageName != context.packageName && shown.isClearable && shown.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0

    private fun alert(shown: StatusBarNotification) = Alert(
        from = shown.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
        key = shown.key, app = labelOf(shown.packageName), text = words(shown.notification.extras).take(MOST_LETTERS), at = shown.postTime, canReply = replyBox(shown) != null,
        buttons = buttons(shown).map { it.title.toString() },
        mail = shown.notification.category == Notification.CATEGORY_EMAIL,
    )

    private fun words(extras: Bundle): String = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()

    private fun replyBox(shown: StatusBarNotification): Notification.Action? = shown.notification.actions?.find { action -> action.remoteInputs?.any(RemoteInput::getAllowFreeFormInput) == true }

    private fun labelOf(app: String): String = try {
        context.packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() }
    } catch (_: PackageManager.NameNotFoundException) {
        app
    }

    private companion object {
        const val MOST_LETTERS = 500
        const val MOST_WAIT_MS = 5_000L
    }
}
