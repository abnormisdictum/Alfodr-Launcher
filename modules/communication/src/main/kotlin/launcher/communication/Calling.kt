package launcher.communication

import launcher.contracts.CallAnswer
import launcher.contracts.Ringing

/** What the launcher says when someone calls. It [asks] what to do only when it can hear the answer. */
fun announcement(ringing: Ringing, asks: Boolean): String = "${ringing.caller.name} is calling." + when {
    !asks -> ""
    CallAnswer.DECLINE_AND_WRITE in ringing.answers -> " Pick up, decline, or decline with a message?"
    else -> " Pick up or decline?"
}

private val SMALL = setOf("please", "the", "it", "call", "this")
private val PICKING_UP = setOf("pick", "up", "pickup", "answer", "accept")
private val DECLINING = setOf("decline", "declined", "reject")
private val WRITING = setOf("with", "a", "and", "send", "message", "text")

/**
 * What [heard] means as an answer to [announcement], by plain rules and never with an AI. Nothing else may be said:
 * picking up lets the caller hear the room, so "I'll pick up the kids" must not do it.
 */
fun callAnswer(heard: String): CallAnswer? {
    val said = words(heard) - SMALL
    return when {
        said.isEmpty() -> null
        PICKING_UP.containsAll(said) && said != setOf("up") && said != setOf("pick") -> CallAnswer.PICK_UP
        DECLINING.containsAll(said) -> CallAnswer.DECLINE
        (DECLINING + WRITING).containsAll(said) && ("message" in said || "text" in said) && said.any { it in DECLINING } -> CallAnswer.DECLINE_AND_WRITE
        else -> null
    }
}
