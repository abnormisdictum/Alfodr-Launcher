package launcher.app

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import launcher.communication.question
import launcher.communication.spoken
import launcher.contracts.Action
import launcher.contracts.Card
import launcher.contracts.Choice
import launcher.contracts.Problem

/** Gets the person's answer to a question: by a tap, or by voice when they are talking. The first answer counts, and silence is never a yes. */
class Consent(private val modules: Modules, private val voice: Voice) {

    suspend fun agrees(action: Action.Own, aloud: Boolean): Boolean = agrees(question(action), spoken(action).takeIf { aloud })

    /** As above, for the question of someone else on this [card]. Its title is read aloud, unless they gave other [words] for that. */
    suspend fun agrees(card: Card.Confirm, words: String, aloud: Boolean): Boolean = agrees(card, words.ifEmpty { card.title }.takeIf { aloud })

    private suspend fun agrees(card: Card.Confirm, words: String?): Boolean = hearing(words, atOnce = true) { modules.communication.use { it.confirm(card) } }

    /** The options are only read aloud to who can't see them, and then the answer has to wait: it may be one of the words that are read. */
    suspend fun choose(title: String, options: List<String>, aloud: Boolean, canKeep: Boolean = false): Choice? {
        val seen = modules.communication.use { it.seen }
        val question = if (seen) title else title + options.withIndex().joinToString(" ", " ") { "${it.index + 1}: ${it.value}." }
        return hearing(question.takeIf { aloud }, atOnce = seen) { modules.communication.use { it.choose(Card.Choose(title, options, canKeep)) } }
    }

    /** Listens once for the answer to the question on the screen; false when it was not understood. */
    suspend fun listen(): Boolean = voice.listen()?.let { heard -> modules.communication.use { it.hear(heard) } } ?: false

    /** Waits for [answer] while asking [question] aloud, when there is one. With [atOnce], it can be answered before it is read to the end. */
    private suspend fun <T> hearing(question: String?, atOnce: Boolean = false, answer: suspend () -> T): T = coroutineScope {
        val ear = question?.let { launch { askAloud(it, atOnce) } }
        try {
            answer()
        } finally {
            ear?.cancel()
        }
    }

    private suspend fun askAloud(question: String, atOnce: Boolean) {
        try {
            Asking(voice::say, { voice.listen(it) }) { heard, own -> modules.communication.use { it.hear(heard, own) } }.ask(question, atOnce)
        } catch (_: Problem) {
            // The question is still on the screen, so a tap answers it.
        }
    }
}
