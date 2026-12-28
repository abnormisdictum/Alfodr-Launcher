package launcher.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.telephony.TelephonyManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** ONLY FOR A TRIAL, never for a release: when the phone rings, finds out whether the launcher can speak and hear, and tells it in a notification. It never touches the call. */
class RingingTrial : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) != TelephonyManager.EXTRA_STATE_RINGING) return
        // Android tells it twice: with and without the number.
        if (busy.compareAndSet(false, true)) scope.launch { try { attempt(context.applicationContext as LauncherApp) } finally { busy.set(false) } }
    }

    private suspend fun attempt(app: LauncherApp) {
        val lines = mutableListOf("Digital assistant: ${yes(app.modules.assistant.use { it.chosen })}", "Locked: ${yes(app.phone.isLocked)}", "Screen shows the launcher: ${yes(app.phone.screen?.hasWindowFocus() == true)}")
        val voice = Voice(app.modules, app.phone, scope) {}
        delay(3_000)
        lines += "Spoke: " + outcome { voice.say("This is a trial. Please say: pick up."); "yes" }
        val ears = Ears(app)
        lines += "Understood: " + outcome { ears.watch { withTimeoutOrNull(15_000) { voice.listen() } }?.let { "“$it”" } ?: "nothing" }
        lines += "Android let it hear: ${yes(ears.open)}"
        lines += "Loudest sound: ${"%.3f".format(ears.loudest)}"
        tell(app, lines)
    }

    /** What came of [step], or why it failed. */
    private suspend fun outcome(step: suspend () -> String): String = try { step() } catch (failure: Exception) { "no, ${failure.javaClass.simpleName}: ${failure.message}" }

    private fun tell(app: LauncherApp, lines: List<String>) {
        app.modules.note("Trial while ringing\n" + lines.filterNot { it.startsWith("Understood: “") }.joinToString("\n"))
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Trial while ringing", NotificationManager.IMPORTANCE_DEFAULT))
        val text = lines.joinToString("\n")
        manager.notify(System.currentTimeMillis().toInt(), Notification.Builder(app, CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Trial while ringing").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).build())
    }

    /** Watches what reaches the microphone. Android gives silence, not an error, to an app that may not hear. */
    private class Ears(private val app: LauncherApp) {
        var open = false
        var loudest = 0f

        suspend fun <T> watch(listening: suspend () -> T): T = coroutineScope {
            val watching = launch { while (true) { look(); delay(100) } }
            try { listening() } finally { watching.cancel() }
        }

        private fun look() {
            loudest = maxOf(loudest, app.view.value.loudness)
            val recordings = app.getSystemService(AudioManager::class.java).activeRecordingConfigurations
            if (recordings.any { !it.isClientSilenced }) open = true
        }
    }

    private companion object {
        const val CHANNEL = "trial"
        val busy = AtomicBoolean()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        fun yes(it: Boolean) = if (it) "yes" else "no"
    }
}
