package launcher.communication

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Card
import launcher.contracts.Choice
import launcher.contracts.View

/**
 * Talks with the person: it prepares [view], which is all there is to draw, and takes their answers.
 * A question can be answered by voice or by a tap, and the first answer counts.
 */
class Communication(private val view: MutableStateFlow<View>) {
    @Volatile private var waiting: CompletableDeferred<Choice>? = null

    fun show(change: (View) -> View) = view.update(change)

    /** Shows [card] and waits for the yes or no. */
    suspend fun confirm(card: Card.Confirm): Boolean = ask(card).index == YES

    /** Shows [card] and waits for the choice, or null when it was dropped. */
    suspend fun choose(card: Card.Choose): Choice? = ask(card).takeIf { it.index in card.options.indices }

    /** Whether the person can see now what is on the card. */
    val seen: Boolean get() = view.value.let { it.awake && (it.onScreen || it.bubble) }

    fun answer(yes: Boolean) = pick(Choice(if (yes) YES else DROPPED))

    fun pick(choice: Choice) {
        waiting?.complete(choice)
    }

    /** Takes what was [heard] as the answer to the card on the screen; false when it isn't clear. [own] is what the launcher itself was saying meanwhile. */
    fun hear(heard: String, own: String = ""): Boolean {
        val answer = when (val card = view.value.card) {
            is Card.Confirm -> when (if (own.isEmpty()) yesOrNo(heard) else yesOrNo(heard, own)) { Said.YES -> YES; Said.NO -> DROPPED; Said.UNCLEAR -> null }
            is Card.Choose -> (words(heard) - words(own)).joinToString(" ").let { theirs -> whichOne(theirs, card.options) ?: DROPPED.takeIf { yesOrNo(theirs) == Said.NO } }
            null -> null
        }
        answer?.let { pick(Choice(it, always = saysAlways(heard))) }
        return answer != null
    }

    private suspend fun ask(card: Card): Choice {
        val answer = CompletableDeferred<Choice>()
        waiting = answer
        show { it.copy(card = card) }
        try {
            return answer.await()
        } finally {
            waiting = null
            show { it.copy(card = null) }
        }
    }

    private companion object {
        const val YES = 0
        const val DROPPED = -1
    }
}
