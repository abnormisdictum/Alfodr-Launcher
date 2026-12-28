package launcher.app

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.apptools.AppNews
import launcher.communication.announcement
import launcher.communication.callAnswer
import launcher.contracts.Access
import launcher.contracts.CallAnswer
import launcher.contracts.Caller
import launcher.contracts.News
import launcher.contracts.Problem
import launcher.contracts.Ringing
import launcher.contracts.SayWho
import launcher.contracts.View
import org.json.JSONObject

/** Tells the person who calls, hears what they want to do, and has the phone app do it. */
class CallKeeper(private val modules: Modules, private val phone: Phone, private val voice: Voice, private val view: MutableStateFlow<View>) {

    /** Asks the phone apps to tell of calls, or not to, as the person chose. */
    suspend fun follow() {
        val wanted = if (choices().sayWho == SayWho.NEVER) emptySet() else setOf(AppNews.RINGING)
        modules.news.useAside { it.follow(wanted) }
    }

    /** Who calls, now that [news] came; null when nobody does any more. */
    suspend fun caller(news: News): Caller? = modules.news.useAside { it.caller(news) }?.takeIf(Caller::ringing)

    /** Whether the launcher may say now who calls. The log tells why not. */
    fun maySpeak(): Boolean {
        val why = modules.surroundings.use { it.whySilent(choices().sayWho) } ?: return true
        modules.note("A call isn't announced: $why")
        return false
    }

    /** Shows and says that [caller] calls, and gives what the person answers aloud; null when they don't. */
    suspend fun announce(caller: Caller): CallAnswer? {
        val ringing = Ringing(caller, answers(caller))
        view.update { it.copy(ringing = ringing) }
        val hears = hears()
        delay(RINGS_MS)
        // The launcher never speaks while the person talks with it.
        if (view.value.doing.isNotEmpty()) return null.also { modules.note("A call isn't announced: the launcher is busy") }
        modules.note("A call is announced, and the launcher ${if (hears) "listens" else "doesn't listen"}")
        pause(caller)
        voice.say(announcement(ringing, hears))
        return if (hears) voice.listen(patience = PATIENCE_S)?.let(::callAnswer)?.takeIf { it in ringing.answers } else null
    }

    /** Has the phone app do what the person chose. */
    suspend fun act(caller: Caller, answer: CallAnswer) = when (answer) {
        CallAnswer.PICK_UP -> tell(caller, "answer_call", JSONObject().put("speaker", if (modules.surroundings.use { it.headset }) "no" else "yes"))
        CallAnswer.DECLINE, CallAnswer.DECLINE_AND_WRITE -> tell(caller, "decline_call")
    }

    /** A message can only go to someone in the contacts, and not from a locked phone. */
    private fun answers(caller: Caller) = CallAnswer.entries.filter { it != CallAnswer.DECLINE_AND_WRITE || !phone.isLocked && Access.CONTACTS in phone.granted && modules.contacts.use { all -> all.find(caller.name) }.isNotEmpty() }

    /** Whether the person wants to answer aloud, and Android lets the launcher hear. */
    private fun hears() = choices().let { it.hearCalls && !it.tapOnly && (it.hearLocked || !phone.isLocked) } &&
        Access.MICROPHONE in phone.granted && (view.value.onScreen || modules.assistant.use { it.chosen })

    /** Stops the ringing for a moment. A phone app that can't do that rings on, and the launcher speaks over it. */
    private suspend fun pause(caller: Caller) = try { tell(caller, "pause_ringing") } catch (no: Problem) { modules.detail("The ringing isn't paused: ${no.message}") }

    private suspend fun tell(caller: Caller, tool: String, arguments: JSONObject = JSONObject()) { modules.appTools.useAside { it.use(caller.door, tool, arguments, looks = false, callId = caller.id) } }

    private fun choices() = modules.settings.use { it.read() }

    private companion object {
        /** So long the phone rings as always, before the launcher says anything. */
        const val RINGS_MS = 3_000L
        const val PATIENCE_S = 6
    }
}
