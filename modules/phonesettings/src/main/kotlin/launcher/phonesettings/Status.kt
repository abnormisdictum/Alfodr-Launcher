package launcher.phonesettings

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs

/** How the phone is, in lines to read. */
class Status(private val context: Context) {
    fun lines(): List<String> = listOf(battery(), storage(), network(), sound())

    private fun battery(): String {
        val battery = context.getSystemService(BatteryManager::class.java)
        return "Battery: ${battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%" + if (battery.isCharging) ", charging" else ""
    }

    private fun storage() = StatFs(Environment.getDataDirectory().path).let { "Storage: %.1f of %.0f GB free".format(it.availableBytes / 1e9, it.totalBytes / 1e9) }

    @Suppress("DEPRECATION") // the replacement can also open connections, which only the connection manager may
    private fun network() = "Network: " + when (val kind = context.getSystemService(ConnectivityManager::class.java).activeNetworkInfo?.typeName) { null -> "none"; "WIFI" -> "Wi-Fi"; "MOBILE" -> "mobile data"; else -> kind }

    private fun sound(): String {
        val audio = context.getSystemService(AudioManager::class.java)
        val ringer = when (audio.ringerMode) { AudioManager.RINGER_MODE_SILENT -> "silent"; AudioManager.RINGER_MODE_VIBRATE -> "vibrate"; else -> "sound on" }
        val quiet = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        val media = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return "Sound: $ringer, media volume $media%, do not disturb ${if (quiet) "on" else "off"}"
    }
}
