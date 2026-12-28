package launcher.surroundings

import android.app.NotificationManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import launcher.contracts.SayWho

/** Knows whether this is a moment to speak without being asked. */
class Surroundings(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Whether sound goes to something other than the phone's own speaker. Android doesn't tell a Bluetooth headset from a car. */
    val headset: Boolean get() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADSETS }

    /** Why the launcher may not speak up now, for someone who wants it to say [who] calls; null when it may. */
    fun whySilent(who: SayWho): String? = when {
        who == SayWho.NEVER -> "names are never said"
        quiet() -> "Do Not Disturb is on"
        inCall() -> "another call is going on"
        headset -> null
        who == SayWho.HEADSET -> "no headset is connected"
        muted() -> "the phone is muted"
        else -> null
    }

    private fun quiet() = notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL

    private fun inCall() = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION

    /** The phone is set to ring without a sound. */
    private fun muted() = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL

    private companion object {
        val HEADSETS = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_HEARING_AID, BLE_HEADSET,
        )

        /** [AudioDeviceInfo.TYPE_BLE_HEADSET], which Android has a name for only since version 12. */
        const val BLE_HEADSET = 26
    }
}
