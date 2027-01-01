package launcher.app

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.AppAnswer
import launcher.contracts.AppQuestion
import launcher.contracts.AppReply
import launcher.contracts.Problem
import launcher.contracts.Said

/**
 * Has another app do something that it may have to ask the person about first. [open] has it begin, [ask] gets the person's yes or
 * no to its question, and [answer] takes that back to the app, once. The launcher decides nothing here, and no AI hears of the question. After a no, every app's answer reads the same.
 */
internal class AppAsking(private val open: suspend () -> AppReply, private val ask: suspend (AppQuestion) -> Boolean, private val answer: suspend (AppQuestion, Said) -> AppAnswer, private val note: (String) -> Unit) {

    suspend fun run(): AppAnswer = when (val first = open()) {
        is AppAnswer -> first
        is AppQuestion -> pass(first, said(first))
    }

    private suspend fun said(question: AppQuestion): Said = try {
        when (withTimeoutOrNull(PATIENCE_MS) { ask(question) }) { true -> Said.YES; false -> Said.NO; null -> Said.NOTHING }
    } catch (stopped: Throwable) {
        // The app waits for an answer, also when the person ended the request.
        withContext(NonCancellable) { try { pass(question, Said.NOTHING) } catch (_: Problem) { } }
        throw stopped
    }

    /** The log gets the beginning of the code, by which the app's own log can be compared, but never the question. */
    private suspend fun pass(question: AppQuestion, said: Said): AppAnswer {
        note("${question.code.take(NOTED)}: the person said ${said.name.lowercase()}")
        val answer = answer(question, said)
        return if (said == Said.NO) AppAnswer("OK, I won't.", refused = true) else answer
    }

    private companion object {
        /** A little less than the five minutes for which the app takes an answer. */
        const val PATIENCE_MS = 290_000L
        const val NOTED = 8
    }
}
