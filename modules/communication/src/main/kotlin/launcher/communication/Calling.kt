package launcher.communication

import launcher.contracts.CallAnswer
import launcher.contracts.HeardAnswer
import launcher.contracts.Ringing

/**
 * What the launcher says when someone calls. It [asks] what to do only when it can hear the answer. The question holds none
 * of the words that answer it: the launcher hears itself, and must never pick up because of that.
 */
fun announcement(ringing: Ringing, asks: Boolean): String = "${ringing.caller.name} is calling." + if (asks) " $WHAT_TO_DO" else ""

/** What the launcher says when it didn't understand the answer. After the [last] time it listens no more. */
fun callQuestionAgain(last: Boolean): String = "I didn't understand that. " + if (last) "Please tap your answer." else WHAT_TO_DO

private const val WHAT_TO_DO = "What shall I do?"

private val SMALL = setOf("please", "the", "it", "call", "this")
private val PICKING_UP = setOf("pick", "up", "pickup", "answer", "accept")
private val DECLINING = setOf("decline", "declined", "reject")

/** "Decline with a message", and after it the message itself, if there is one. */
private val WRITING = Regex("""\W*(?:please )?(?:decline|declined|reject)(?: it| the call| this call)?\W+(?:with|and send)(?: a| the)? (?:message|text)\b(?:\W+(?:saying|that says)\b)?\W*(.*)""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

/**
 * What [heard] means as an answer to [announcement], by plain rules and never with an AI. Only a message may follow:
 * picking up lets the caller hear the room, so "I'll pick up the kids" must not do it.
 */
fun callAnswer(heard: String): HeardAnswer? {
    WRITING.matchEntire(heard.trim())?.let { return HeardAnswer(CallAnswer.DECLINE_AND_WRITE, messageIn(it.groupValues[1])) }
    val said = words(heard) - SMALL
    return when {
        said.isEmpty() -> null
        PICKING_UP.containsAll(said) && said != setOf("up") && said != setOf("pick") -> HeardAnswer(CallAnswer.PICK_UP)
        DECLINING.containsAll(said) -> HeardAnswer(CallAnswer.DECLINE)
        else -> null
    }
}

/** [rest] as a message of its own; empty when it is only a polite word. */
private fun messageIn(rest: String): String = if ((words(rest) - SMALL).isEmpty()) "" else rest.trim().replaceFirstChar(Char::uppercase)
