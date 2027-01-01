package launcher.contracts

/**
 * A tool that another [app] on this phone lends the launcher, through its [door], while the person has it switched on there.
 * [title] is what it does, in words for the person, and [domain] the part of the phone it belongs to. It either only [looks] or
 * changes something. [kinds] are the JSON types of its inputs. When the app [asks] the person for a yes itself, the launcher doesn't.
 * It is no longer [on] when the app had it before, and the person switched it off there.
 */
data class AppTool(val app: App, val door: String, val tool: Tool, val title: String, val domain: Domain, val looks: Boolean, val kinds: Map<String, String> = emptyMap(), val asks: Boolean = false, val on: Boolean = true)

/** What comes back from another app that was asked to do something. */
sealed interface AppReply

/** What another app answers: [text] is a sentence, [data] is JSON, and the [files] go with them. [refused] when it would say the same to anyone who asks again. [words] is whose words are in it, when that is known. */
class AppAnswer(val text: String, val data: String = "{}", val files: List<Attachment> = emptyList(), val refused: Boolean = false, val words: Whose? = null) : AppReply

/** What another app has to ask the person first. Its first line is the whole question. The answer goes back with the [code], which works once. The launcher's own phone tools bring the whole [card], and what to say [aloud]. [target] is whom or what it is about, if the app tells. */
data class AppQuestion(val code: String, val text: String, val card: Card.Confirm? = null, val aloud: String = "", val target: Target? = null) : AppReply

/** What the person said to an [AppQuestion]. Nothing counts as a yes but a yes, and [STANDING]: one that they gave before, for this and from then on. */
enum class Said { YES, STANDING, NO, NOTHING }
