package launcher.app

import launcher.communication.announcement
import launcher.communication.callAnswer
import launcher.communication.callQuestionAgain
import launcher.contracts.HeardAnswer
import launcher.contracts.Ringing

/** Tells who calls with [say], or with [talk], which hears the person meanwhile and after. [pause] keeps the phone quiet for a while longer, and [note] is for the log, which never has what was said. */
class CallQuestion(
    private val say: suspend (String) -> Unit,
    private val talk: suspend (String) -> String?,
    private val pause: suspend () -> Unit,
    private val note: (String) -> Unit,
) {
    /** The answer to [ringing]; null when there is none, or when the launcher [hears] nothing now. Asks once more when it didn't understand. */
    suspend fun ask(ringing: Ringing, hears: Boolean): HeardAnswer? {
        if (!hears) return null.also { sayQuietly(announcement(ringing, asks = false)) }
        for (words in listOf(announcement(ringing, asks = true), callQuestionAgain(last = false))) {
            pause()
            val heard = talk(words) ?: return null.also { note("Nobody answered aloud") }
            callAnswer(heard)?.takeIf { it.answer in ringing.answers }?.let { return it.also { note("Answered aloud: ${it.answer}, with a message: ${it.message.isNotEmpty()}") } }
            note("An answer to a call was heard, but not understood")
        }
        sayQuietly(callQuestionAgain(last = true))
        return null
    }

    private suspend fun sayQuietly(words: String) {
        pause()
        say(words)
    }
}
