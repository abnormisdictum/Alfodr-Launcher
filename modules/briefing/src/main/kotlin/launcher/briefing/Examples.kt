package launcher.briefing

import launcher.contracts.Domain

/** Something a person may say, and the [tool] that does it. */
private class Example(val words: String, val tool: String)

/** Most parts show both: a tool that the AI has from the start, and one that it has to search for first. */
private val EXAMPLES: Map<Domain, List<Example>> = mapOf(
    Domain.CALLS to listOf(Example("Ring my sister", "call"), Example("Who tried to reach me?", "missed_calls")),
    Domain.MESSAGES to listOf(Example("Tell my boss I'm late", "send_message"), Example("What did Sam text?", "read_messages")),
    Domain.EMAIL to listOf(Example("Any mail from the bank?", "search_mail"), Example("Mail Sam the address", "send_mail")),
    Domain.CONTACTS to listOf(Example("What is Sam's number?", "find_contact")),
    Domain.CALENDAR to listOf(Example("What is on tomorrow?", "read_calendar"), Example("Cancel my lunch", "find_event")),
    Domain.CLOCK to listOf(Example("Wake me at 7", "set_alarm"), Example("How long is left?", "see_timers")),
    Domain.NOTIFICATIONS to listOf(Example("What came in?", "read_notifications"), Example("Any WhatsApp from Sam?", "read_notifications")),
    Domain.APPS to listOf(Example("Open the camera app", "open_app")),
    Domain.MEDIA to listOf(Example("Play some jazz", "play"), Example("Next song", "media_control")),
    Domain.PLACES to listOf(Example("Take me home", "navigate"), Example("Where am I?", "where_am_i")),
    Domain.FILES to listOf(Example("Look at this photo", "pick_photo"), Example("Keep that in a file", "save_text")),
    Domain.DEVICE to listOf(Example("Torch on", "phone_setting"), Example("Only vibrate", "set_ring_mode"), Example("Is it charging?", "phone_status")),
)

/**
 * One line for each part of the phone, with only tools that are there: an example of any other would have the AI ask for what it can't get.
 * It has the tools [atOnce] from the start. For those that it can [find], the example shows how.
 */
internal fun examples(atOnce: Set<String>, find: Set<String>): String {
    fun way(domain: String, tool: String) = if (tool in atOnce) tool else "search_phone_tools $domain, then $tool"
    val lines = EXAMPLES.mapNotNull { (part, all) ->
        val domain = part.name.lowercase()
        all.filter { it.tool in atOnce || it.tool in find }.joinToString(" ") { "\"${it.words}\": ${way(domain, it.tool)}." }.ifEmpty { null }?.let { "$domain: $it" }
    }
    return if (lines.isEmpty()) "" else lines.joinToString("\n", "Examples for each part of the phone:\n", "\n")
}
