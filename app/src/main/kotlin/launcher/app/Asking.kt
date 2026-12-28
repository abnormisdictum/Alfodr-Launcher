package launcher.app

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Asks something aloud with [say] and hears the answer with [listen], which is told whether the launcher talks meanwhile. [answers] tells whether that was an answer, given what the launcher itself was saying. */
internal class Asking(private val say: suspend (String) -> Unit, private val listen: suspend (Boolean) -> String?, private val answers: (String, String) -> Boolean) {

    /** Reads [question] and waits for the answer, a few times: with [atOnce] from the first word on, otherwise after the last. */
    suspend fun ask(question: String, atOnce: Boolean) {
        if (answered(question, atOnce)) return
        // Without "yes" or "no" in it: the launcher hears itself.
        repeat(MOST_TRIES - 1) { if (answered("Sorry, I didn't catch that. Say it again, or tap.", atOnce = true)) return }
    }

    /** Says [words], and listens until they are over and once after that. */
    private suspend fun answered(words: String, atOnce: Boolean): Boolean = coroutineScope {
        val reading = launch { say(words) }
        if (!atOnce) reading.join()
        while (true) {
            val own = if (reading.isActive) words else ""
            if (listen(own.isNotEmpty())?.let { answers(it, own) } == true) return@coroutineScope true.also { reading.cancel() }
            if (own.isEmpty()) return@coroutineScope false
        }
        @Suppress("UNREACHABLE_CODE") false
    }

    private companion object {
        const val MOST_TRIES = 3
    }
}
