package launcher.app

import launcher.communication.announcement
import launcher.communication.callAnswer
import launcher.communication.callQuestionAgain
import launcher.contracts.HeardAnswer
import launcher.contracts.Ringing

/** Says who calls and hears what the person wants to do, by [say] and [listen]. [pause] keeps the phone quiet for a while longer, and [note] is for the log, which never has what was said. */
class CallQuestion(
    private val say: suspend (String) -> Unit,
    private val listen: suspend () -> String?,
    private val pause: suspend () -> Unit,
    private val note: (String) -> Unit,
) {
    /** The answer to [ringing]; null when there is none, or when the launcher [hears] nothing now. Asks once more when it didn't understand. */
    suspend fun ask(ringing: Ringing, hears: Boolean): HeardAnswer? {
        pause()
        say(announcement(ringing, hears))
        if (!hears) return null
        repeat(TIMES) { time ->
            pause()
            val heard = listen() ?: return null.also { note("Nobody answered aloud") }
            callAnswer(heard)?.takeIf { it.answer in ringing.answers }?.let { return it.also { note("Answered aloud: ${it.answer}, with a message: ${it.message.isNotEmpty()}") } }
            note("An answer to a call was heard, but not understood")
            pause()
            say(callQuestionAgain(ringing, last = time == TIMES - 1))
        }
        return null
    }

    private companion object {
        const val TIMES = 2
    }
}
