package launcher.contracts

/** Something changed in the other app [app]: it tells which, by the address [uri], and not what. */
data class News(val app: String, val uri: String)

/** Someone who calls, as the phone app behind [door] tells it. [name] can always be said aloud. No longer [ringing] when it was answered, declined or missed. */
data class Caller(val door: String, val id: String, val name: String, val relation: String, val ringing: Boolean)

/** When the launcher says aloud who calls or wrote. */
enum class SayWho { ALWAYS, HEADSET, NEVER }
