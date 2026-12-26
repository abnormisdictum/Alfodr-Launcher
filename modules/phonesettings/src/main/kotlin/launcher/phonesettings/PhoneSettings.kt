package launcher.phonesettings

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlin.math.roundToInt
import launcher.contracts.Loudness
import launcher.contracts.Problem
import launcher.contracts.RingMode
import launcher.contracts.SettingsPage

/** Changes a setting of the phone, or opens Android's page for it where apps may not change it. */
class PhoneSettings(private val context: Context) {

    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    /** The volume [of] something. Media is music, videos and the launcher's voice. */
    fun volume(percent: Int, of: Loudness) = quietly {
        val stream = STREAMS.getValue(of)
        audio.setStreamVolume(stream, (audio.getStreamMaxVolume(stream) * percent / 100f).roundToInt(), AudioManager.FLAG_SHOW_UI)
    }

    fun ring(mode: RingMode) = quietly { audio.ringerMode = RINGERS.getValue(mode) }

    /** Turns the launcher's own quiet mode on, for [minutes] if given, or off. Android keeps the others' apart. */
    fun quiet(on: Boolean, minutes: Int?) = quietly {
        val end = PendingIntent.getBroadcast(context, 0, Intent(context, QuietEnd::class.java), PendingIntent.FLAG_IMMUTABLE)
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.cancel(end)
        notifications.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        if (on && minutes != null) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60_000L, end)
    }

    /** Whether it is still quiet although the launcher's own quiet mode is off: then somebody else wants it. */
    fun stillQuiet(): Boolean = notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL

    fun rotation(auto: Boolean) = write(Settings.System.ACCELEROMETER_ROTATION, if (auto) 1 else 0)

    fun screenTimeout(seconds: Int) = write(Settings.System.SCREEN_OFF_TIMEOUT, seconds * 1000)

    private fun write(name: String, value: Int) {
        if (!Settings.System.canWrite(context)) throw Problem("The launcher may not change the screen yet. Allow it in Settings, Phone access.")
        Settings.System.putInt(context.contentResolver, name, value)
    }

    private fun <T> quietly(block: () -> T): T = try {
        block()
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not silence the phone yet. Allow “Do not disturb” in Settings, Phone access.", cause = refused)
    }

    fun brightness(percent: Int) {
        if (!Settings.System.canWrite(context)) throw Problem("The launcher may not change the brightness yet. Allow it in Settings, Phone access.")
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (BRIGHTEST * percent / 100f).roundToInt().coerceAtLeast(DARKEST))
    }

    fun torch(on: Boolean) {
        val cameras = context.getSystemService(CameraManager::class.java)
        val light = cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: throw Problem("This phone has no torch.")
        cameras.setTorchMode(light, on)
    }

    fun open(page: SettingsPage) {
        val intent = Intent(PAGES.getValue(page))
        if (page == SettingsPage.THIS_APP) intent.data = Uri.fromParts("package", context.packageName, null)
        try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (missing: ActivityNotFoundException) { throw Problem("This phone has no such page.", cause = missing) }
    }

    internal companion object {
        val STREAMS = mapOf(Loudness.MEDIA to AudioManager.STREAM_MUSIC, Loudness.RING to AudioManager.STREAM_RING, Loudness.ALARM to AudioManager.STREAM_ALARM, Loudness.CALL to AudioManager.STREAM_VOICE_CALL)
        val RINGERS = mapOf(RingMode.SOUND to AudioManager.RINGER_MODE_NORMAL, RingMode.VIBRATE to AudioManager.RINGER_MODE_VIBRATE, RingMode.SILENT to AudioManager.RINGER_MODE_SILENT)
        const val BRIGHTEST = 255

        /** Still bright enough to find the way back. */
        const val DARKEST = 5
        val PAGES = mapOf(
            SettingsPage.WIFI to Settings.ACTION_WIFI_SETTINGS,
            SettingsPage.BLUETOOTH to Settings.ACTION_BLUETOOTH_SETTINGS,
            SettingsPage.MOBILE_DATA to Settings.ACTION_DATA_ROAMING_SETTINGS,
            // Android has no address of its own for the hotspot's page: this one leads there.
            SettingsPage.HOTSPOT to Settings.ACTION_WIRELESS_SETTINGS,
            SettingsPage.SIM_CARDS to if (Build.VERSION.SDK_INT >= 31) Settings.ACTION_MANAGE_ALL_SIM_PROFILES_SETTINGS else Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
            SettingsPage.VPN to Settings.ACTION_VPN_SETTINGS,
            SettingsPage.NFC to Settings.ACTION_NFC_SETTINGS,
            SettingsPage.STORAGE to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            SettingsPage.SECURITY to Settings.ACTION_SECURITY_SETTINGS,
            SettingsPage.PRIVACY to Settings.ACTION_PRIVACY_SETTINGS,
            SettingsPage.ACCESSIBILITY to Settings.ACTION_ACCESSIBILITY_SETTINGS,
            SettingsPage.LANGUAGE to Settings.ACTION_LOCALE_SETTINGS,
            SettingsPage.DATE to Settings.ACTION_DATE_SETTINGS,
            SettingsPage.LOCATION to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
            SettingsPage.FLIGHT_MODE to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            SettingsPage.DISPLAY to Settings.ACTION_DISPLAY_SETTINGS,
            SettingsPage.SOUND to Settings.ACTION_SOUND_SETTINGS,
            SettingsPage.BATTERY to Intent.ACTION_POWER_USAGE_SUMMARY,
            SettingsPage.APPS to Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            SettingsPage.HOME to Settings.ACTION_HOME_SETTINGS,
            SettingsPage.ASSISTANT to Settings.ACTION_VOICE_INPUT_SETTINGS,
            SettingsPage.THIS_APP to Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            SettingsPage.ALL to Settings.ACTION_SETTINGS,
        )
    }
}
