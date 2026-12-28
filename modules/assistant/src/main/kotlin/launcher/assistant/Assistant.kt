package launcher.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/** Knows whether the person chose the launcher as the phone's digital assistant. */
class Assistant(private val context: Context) {
    val chosen: Boolean get() = VoiceInteractionService.isActiveService(context, ComponentName(context, AssistantService::class.java))
}

/** Does nothing itself: while it is the chosen assistant, Android keeps the launcher running and lets it hear. */
class AssistantService : VoiceInteractionService()

/** Android asks it what to do at the assistant gesture. */
class GestureService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = Gesture(this)
}

/** Opens the launcher, listening, in place of a window of its own. */
private class Gesture(context: Context) : VoiceInteractionSession(context) {
    override fun onPrepareShow(args: Bundle?, showFlags: Int) = setUiEnabled(false)

    override fun onShow(args: Bundle?, showFlags: Int) {
        context.startActivity(Intent(Intent.ACTION_ASSIST).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
