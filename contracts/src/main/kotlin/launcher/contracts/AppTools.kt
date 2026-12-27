package launcher.contracts

/**
 * A tool that another [app] on this phone lends the launcher, through its [door], while the person has it switched on there.
 * [title] is what it does, in words for the person, and [domain] the part of the phone it belongs to. It either only [looks] or
 * changes something. [kinds] are the JSON types of its inputs.
 */
data class AppTool(val app: App, val door: String, val tool: Tool, val title: String, val domain: Domain, val looks: Boolean, val kinds: Map<String, String> = emptyMap())

/** What another app answers: [text] is a sentence, [data] is JSON, and the [files] go with them. */
class AppAnswer(val text: String, val data: String, val files: List<Attachment> = emptyList())
