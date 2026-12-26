package launcher.communication

import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Asks
import launcher.contracts.App
import launcher.contracts.Card
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.Sim

/** The question to ask before [action]: exactly what will be done, so that the yes is to that. */
fun question(action: Action): Card.Confirm = when (action) {
    is Action.Call -> Card.Confirm("Call ${action.to.name}?", listOf(action.to.name to numberOf(action.to)) + sim(action.sim) + if (action.speaker) listOf("Speaker" to "On") else emptyList(), "Call", "Don't call")
    is Action.SendText -> Card.Confirm("Send this to ${action.to.name}?", listOf(action.to.name to "Text message, " + numberOf(action.to)) + sim(action.sim) + message(action.text, action.language, action.original), "Send", "Don't send")
    is Action.WriteInApp -> Card.Confirm("Write this to ${action.to.name}?", listOf(action.to.name to "${nameOf(action.app)}, " + numberOf(action.to)) + message(action.text, action.language, action.original), "Open ${nameOf(action.app)}", "Don't write")
    is Action.Reply -> Card.Confirm("Reply to ${action.to.from}?", listOf(action.to.from to action.to.app) + message(action.text, action.language, action.original), "Send", "Don't send")
    is Action.Remember -> Card.Confirm("Remember this?", listOf("In the Launcher project's memory" to action.note), "Remember", "No")
    is Action.AddAppointment -> Card.Confirm("Add this to your calendar?", listOf("What" to action.what.title, "When" to whenIs(action.what), "Where" to action.what.place, "Calendar" to action.calendar?.name.orEmpty()).filter { it.second.isNotEmpty() }, "Add", "Don't add")
    is Action.AskAgent -> Card.Confirm("Give this to your agent?", listOf("On your server" to action.text) + fromNowOn(action), "Give it", "Don't")
    else -> Card.Confirm("Do this?", listOf("What" to doing(action)), "Yes", "No")
}

private fun nameOf(app: Messenger?) = app?.label ?: "a messenger app"

private fun sim(sim: Sim?) = if (sim == null) emptyList() else listOf("SIM card" to sim.name + if (sim.roaming) ", abroad now: it may cost more" else "")

/** A yes counts for the whole chat, so that has to be said with the question. */
private fun fromNowOn(action: Action.AskAgent): List<Pair<String, String>> {
    val about = action.about ?: return emptyList()
    return when (action.asks) {
        Asks.EVERY_TIME -> emptyList()
        Asks.ONCE_PER_PART -> listOf("In this chat" to "Your agent may then read more about ${about.about} without asking again.")
        Asks.ONCE_PER_CHAT -> listOf("In this chat" to "Your agent may then read anything on the phone that you allowed the launcher, without asking again.")
    }
}

/** What the launcher says about [access] before Android asks. */
fun question(access: Access) = Card.Confirm("Allow this?", listOf(access.label to access.why, "Then" to "Android asks too. Its question can cover more than this, but the launcher only uses what you switch on."), "Allow", "Don't allow")

private fun numberOf(person: Person) = listOf(person.kind, person.number).filter(String::isNotEmpty).joinToString(", ")

private fun message(text: String, language: String, original: String) =
    if (language.isEmpty()) listOf("Message" to text) else listOf("Will be sent, in $language" to text, "What it says" to original)

/** What the launcher says while it does [action], or when it has. It never claims more than it knows: another app may still need a tap. */
fun doing(action: Action): String = when (action) {
    is Action.OpenApp -> "Opening ${action.app.label}"
    is Action.OpenShortcut -> "Opening ${action.shortcut.label} in ${action.shortcut.app.label}"
    is Action.Call -> "Calling ${action.to.name}"
    is Action.SendText -> "Sent to ${action.to.name}"
    is Action.WriteInApp -> "Ready in ${nameOf(action.app)}. Press Send there."
    is Action.Timer -> length(action.seconds) + ", starting now"
    is Action.Alarm -> "Alarm set for %02d:%02d".format(action.hour, action.minute) + if (action.days.isEmpty()) "" else ", every " + action.days.joinToString { DayOfWeek.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
    is Action.Navigate -> "Opening the way to ${action.place}"
    is Action.Play -> "Asking ${action.app?.let(App::label) ?: "your music app"} for “${action.what}”"
    is Action.SearchWeb -> "Searching the web for “${action.words}”"
    is Action.Volume -> "Volume at ${action.percent}%"
    is Action.Brightness -> "Brightness at ${action.percent}%"
    is Action.Torch -> if (action.on) "Torch on" else "Torch off"
    is Action.OpenSettings -> "Opening that page in Android's settings. Apps can't switch it, so tap it there."
    is Action.UseTheme -> "Theme changed"
    is Action.Translate -> "Translating"
    is Action.Remember -> "I'll remember that"
    is Action.ReadTexts -> "Reading your messages"
    is Action.ReadNotifications -> "Reading your notifications"
    is Action.ClearNotifications -> "Notifications cleared"
    is Action.Reply -> "Reply handed to ${action.to.app}"
    is Action.ReadCalendar -> "Looking at your calendar"
    is Action.AddAppointment -> "It's in your calendar"
    is Action.RecentCalls -> "Looking at your calls"
    is Action.ListCalendars -> "Looking at your calendars"
    is Action.SearchTools -> "Looking at what the phone can do"
    is Action.FindApp -> "Looking through your apps"
    is Action.SearchKnowledge -> "Searching Knowledge"
    is Action.AskAgent -> "Your agent is working on it"
    is Action.FindAppActions -> "Looking through your apps"
}

/** 5400 as "1 hour 30 minutes". */
internal fun length(seconds: Int): String = listOf(seconds / 3600 to "hour", seconds / 60 % 60 to "minute", seconds % 60 to "second")
    .filter { it.first > 0 }.joinToString(" ") { (count, unit) -> "$count $unit" + if (count == 1) "" else "s" }

/** [text] as a voice should say it, one sentence each: without Markdown marks, links, pictures and code, also code that is still being written. */
fun sentences(text: String): List<String> = text
    .replace(Regex("(?s)```.*?(```|\\z)"), " ").replace(Regex("""!?\[([^\]]*)]\([^)]*\)"""), "$1").replace(Regex("[*_`#>|~]+"), "")
    .lines().flatMap { it.replace(Regex("^\\s*([-+]|\\d+[.)])\\s+"), "").split(Regex("(?<=[.!?…])\\s+")) }
    .map(String::trim).filter { it.any(Char::isLetterOrDigit) }

/** [text] in the pieces a voice gets one by one: its [sentences], the first of them cut at an early pause, so that the voice can begin sooner. */
fun spokenPieces(text: String): List<String> = sentences(text).let { all -> all.take(1).flatMap(::cutAtPause) + all.drop(1) }

/** [sentence] in two at its first pause, unless that comes so early that the voice would stop again at once. */
private fun cutAtPause(sentence: String): List<String> = EARLY_PAUSE.find(sentence)?.let { listOf(it.value.trim(), sentence.drop(it.value.length)) } ?: listOf(sentence)

private val EARLY_PAUSE = Regex("^.{20,}?[,;:–—]\\s+")
