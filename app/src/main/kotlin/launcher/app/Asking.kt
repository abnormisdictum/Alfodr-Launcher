package launcher.app

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Asks something aloud with [say] and hears the answer with [listen], which is told whether the launcher talks meanwhile. [answers] tells whether that was an answer, given what the launcher itself was saying. */
internal class Asking(private val say: suspend (String) -> Unit, private val listen: suspend (Boolean) -> String?, private val answers: (String, String) -> Boolean) {

    /** Reads [question] and waits for the answer: with [atOnce] from the first word on, otherwise after the last. */
    suspend fun ask(question: String, atOnce: Boolean) = coroutineScope {
        val reading = launch { say(question) }
        if (!atOnce) reading.join()
        var tries = 0
        while (tries < MOST_TRIES) {
            val own = if (reading.isActive) question else ""
            if (listen(own.isNotEmpty())?.let { answers(it, own) } == true) break
            if (own.isEmpty()) {
                tries++
                say("Please say yes or no, or tap.")
            }
        }
        reading.cancel()
    }

    private companion object {
        const val MOST_TRIES = 3
    }
}
