package launcher.communication

import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Asks
import launcher.contracts.Card
import launcher.contracts.Domain

/** The question to ask before [action]: exactly what will be done, so that the yes is to that. */
fun question(action: Action.Own): Card.Confirm = when (action) {
    is Action.Remember -> Card.Confirm("Remember this?", listOf("Kept in the memory" to action.note), "Remember", "No")
    is Action.UseAppTool -> Card.Confirm("${action.tool.title}?", shown(action.values) + ("App" to action.tool.app.label), "Yes", "No")
    is Action.UseServerTool -> action.tool.run { Card.Confirm("Let ${server.called} do “$title”?", action.values.map { (name, value) -> name to value.ifEmpty { "(nothing)" } }.ifEmpty { listOf("It gets" to "Only the request itself") } + ("Sent to" to "${server.host}, outside this phone") + ("Tool" to name), "Yes", "No") }
    is Action.TellModel -> Card.Confirm("Give this to your AI?", pictures(action.pictures.size) + listOf("On your server" to action.text) + fromNowOn(action.about, action.asks), "Give it", "Don't")
    else -> Card.Confirm("Do this?", listOf("What" to doing(action)), "Yes", "No")
}

/** The question of another [app], which wrote all of it itself in [text]. The first line is the whole question. */
fun question(app: String, text: String) = Card.Confirm(text.lineSequence().first(), listOf("Asked by" to app) + optional("Details" to text.substringAfter('\n', "").trim()), "Yes", "No")

/** The question before [action] as it is read aloud. Which server gets it is on the screen. */
fun spoken(action: Action.Own): String {
    val card = question(action)
    val said = if (action is Action.UseServerTool) action.values.values else card.details.map { it.second }
    return (listOf(card.title) + said).filter(String::isNotEmpty).joinToString(" ")
}

/** The [values] for another app, as a person can check them. An id says nothing to anyone, and always comes with a name. */
private fun shown(values: Map<String, String>) = values.filterKeys { !it.endsWith("_id") }.map { (name, value) -> name.replace('_', ' ').replaceFirstChar(Char::uppercase) to value.ifEmpty { "(nothing)" } }

private fun optional(vararg details: Pair<String, String>) = details.filter { it.second.isNotEmpty() }

private fun pictures(count: Int) = optional("Pictures" to when (count) { 0 -> ""; 1 -> "One, of the email"; else -> "$count, of the email" })

/** A yes counts for the whole chat, so that has to be said with the question. What is about no part of the phone is from the person's documents. */
private fun fromNowOn(about: Domain?, asks: Asks): List<Pair<String, String>> = when (asks) {
    Asks.EVERY_TIME -> emptyList()
    Asks.ONCE_PER_PART -> listOf("In this chat" to "Your AI may then read more of your ${about?.name?.lowercase() ?: "documents"} without asking again.")
    Asks.ONCE_PER_CHAT -> listOf("In this chat" to "Your AI may then read anything on the phone that you allowed the launcher, without asking again.")
}

/** What the launcher says about [access] before Android asks. */
fun question(access: Access) = Card.Confirm("Allow this?", listOf(access.label to access.why, "Then" to "Android asks too. Its question can cover more than this, but the launcher only uses what you switch on."), "Allow", "Don't allow")

/** What the launcher says while it does [action], or when it has. */
fun doing(action: Action.Own): String = when (action) {
    is Action.UseTheme -> "Theme changed"
    is Action.Translate -> "Translating"
    is Action.Remember -> "I'll remember that"
    is Action.EndConversation -> "Goodbye"
    is Action.UseServerTool -> "${action.tool.title}, by ${action.tool.server.called}"
    is Action.UseAppTool -> "${action.tool.title}, in ${action.tool.app.label}"
    is Action.SearchTools -> "Looking at what the phone can do"
    is Action.SearchKnowledge -> "Searching Knowledge"
    is Action.TellModel -> "Your AI is reading it"
}

/** [text] as a voice should say it, in one piece: without Markdown marks, links, pictures and code. */
fun spoken(text: String): String = text
    .replace(Regex("(?s)```.*?(```|\\z)"), "\n").replace(Regex("""!?\[([^\]]*)]\([^)]*\)"""), "$1").replace(Regex("[*_`#>|~]+"), "")
    .lines().map { it.replace(Regex("^\\s*([-+]|\\d+[.)])\\s+"), "").trim() }
    .filter { it.any(Char::isLetterOrDigit) }.joinToString("\n")
