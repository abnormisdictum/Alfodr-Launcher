package launcher.contracts

/** Something changed in the other app [app]: it tells which, by the address [uri], and not what. */
data class News(val app: String, val uri: String)

/** Someone who calls, as the phone app behind [door] tells it. [name] can always be said aloud. No longer [ringing] when it was answered, declined or missed. */
data class Caller(val door: String, val id: String, val name: String, val relation: String, val ringing: Boolean)

/** When the launcher says aloud who calls or wrote. */
enum class SayWho { ALWAYS, HEADSET, NEVER }

/** What the person wants to do about someone who calls. */
enum class CallAnswer { PICK_UP, DECLINE, DECLINE_AND_WRITE }

/** What the person said to do about a call, and the [message] for the caller if they gave it right away. */
data class HeardAnswer(val answer: CallAnswer, val message: String = "")

/** A call that the launcher told the person about, with the [answers] there are to it now. */
data class Ringing(val caller: Caller, val answers: List<CallAnswer>)
