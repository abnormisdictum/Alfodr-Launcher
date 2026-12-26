package launcher.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaRouter2
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import launcher.contracts.MediaKey
import launcher.contracts.Problem

/** Controls what plays on the phone. Seeing what it is takes the access of [listener], which reads notifications. */
class Media(private val context: Context, private val listener: ComponentName) {

    /** Presses a [key], as on a headset. Android gives it to the app that played last. */
    fun press(key: MediaKey) {
        val audio = context.getSystemService(AudioManager::class.java)
        listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { audio.dispatchMediaKeyEvent(KeyEvent(it, KEYS.getValue(key))) }
    }

    /** What plays or is paused, one line for each app. */
    fun now(): List<String> = try {
        context.getSystemService(MediaSessionManager::class.java).getActiveSessions(listener).mapNotNull(::line)
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not see what plays yet. Allow “Read notifications” in Settings, Phone access.", cause = refused)
    }

    private fun line(app: MediaController): String? {
        val about = app.metadata ?: return null
        val what = listOf(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM).mapNotNull { about.getString(it)?.ifBlank { null } }
        if (what.isEmpty()) return null
        return (if (app.playbackState?.state == PlaybackState.STATE_PLAYING) "Playing" else "Paused") + " in ${nameOf(app.packageName)}: ${what.joinToString(", ")}"
    }

    private fun nameOf(app: String) = context.packageManager.run { runCatching { getApplicationLabel(getApplicationInfo(app, 0)).toString() }.getOrDefault(app) }

    /** Opens Android's choice of speakers and headphones. */
    fun chooseOutput() {
        if (Build.VERSION.SDK_INT >= 34 && MediaRouter2.getInstance(context).showSystemOutputSwitcher()) return
        context.startActivity(Intent(Settings.Panel.ACTION_VOLUME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private companion object {
        val KEYS = mapOf(
            MediaKey.PLAY to KeyEvent.KEYCODE_MEDIA_PLAY, MediaKey.PAUSE to KeyEvent.KEYCODE_MEDIA_PAUSE, MediaKey.STOP to KeyEvent.KEYCODE_MEDIA_STOP, MediaKey.NEXT to KeyEvent.KEYCODE_MEDIA_NEXT,
            MediaKey.PREVIOUS to KeyEvent.KEYCODE_MEDIA_PREVIOUS, MediaKey.FORWARD to KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, MediaKey.BACK to KeyEvent.KEYCODE_MEDIA_REWIND,
        )
    }
}
