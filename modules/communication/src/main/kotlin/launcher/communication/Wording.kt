package launcher.communication

import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Asks
import launcher.contracts.App
import launcher.contracts.Appointment
import launcher.contracts.Card
import launcher.contracts.ContactForm
import launcher.contracts.Domain
import launcher.contracts.Mail
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.Repeat
import launcher.contracts.SayWho
import launcher.contracts.Sim
import launcher.contracts.Which

/** The question to ask before [action]: exactly what will be done, so that the yes is to that. */
fun question(action: Action): Card.Confirm = when (action) {
    is Action.Call -> Card.Confirm("Call ${action.to.name}?", listOf(action.to.name to numberOf(action.to)) + sim(action.sim) + optional("Speaker" to if (action.speaker) "On" else "", "Note" to action.warning), "Call", "Don't call")
    is Action.CallInApp -> Card.Confirm("Call ${action.to.name} in ${action.way?.app?.label}?", listOf(action.to.name to if (action.video) "Video call" else "Voice call"), "Call", "Don't call")
    is Action.CallVoicemail -> Card.Confirm("Call your voicemail?", listOf("Voicemail" to "Your phone network's") + sim(action.sim), "Call", "Don't call")
    is Action.SendText -> Card.Confirm("Send this to ${action.to.name}?", listOf(action.to.name to "Text message, " + numberOf(action.to)) + sim(action.sim) + message(action.text, action.language, action.original) + optional("Length" to if (action.parts > 1) "Counts as ${action.parts} text messages" else ""), "Send", "Don't send")
    is Action.WriteInApp -> Card.Confirm("Write this to ${action.to.name}?", listOf(action.to.name to "${nameOf(action.app)}, " + numberOf(action.to)) + message(action.text, action.language, action.original), "Open ${nameOf(action.app)}", "Don't write")
    is Action.Reply -> Card.Confirm("Reply to ${action.to.from}?", listOf(action.to.from to action.to.app) + message(action.text, action.language, action.original), "Send", "Don't send")
    is Action.WriteGroup -> Card.Confirm("Write this to ${action.to.size} people?", listOf("To" to all(action.to), "Message" to action.text), "Open messages", "Don't write")
    is Action.SendFile -> Card.Confirm("Hand this to ${action.app.label}?", listOf("File" to action.file?.name.orEmpty()) + optional("Message" to action.text) + ("Then" to "You choose there who gets it"), "Open ${action.app.label}", "Don't")
    is Action.WriteEmail -> Card.Confirm("Open this in ${action.app?.label}?", optional("To" to all(action.to), "Cc" to all(action.cc), "Bcc" to all(action.bcc), "Subject" to action.subject, "Message" to action.text, "File" to action.file?.name.orEmpty()) + ("Then" to "Check the sender and press Send there"), "Open ${action.app?.label}", "Don't")
    is Action.AddContact -> if (action.into.isEmpty()) Card.Confirm("Add a new contact?", formOf(action.form) + ("Then" to "Check it in your contacts app and press Save"), "Open contacts", "Don't add") else question(Action.ChangeContact(action.form.copy(name = action.into)))
    is Action.ChangeContact -> Card.Confirm("Add this to ${action.form.name}?", formOf(action.form) + ("Then" to "Pick ${action.form.name} in your contacts app, check it and press Save"), "Open contacts", "Don't add")
    is Action.SendMail -> Card.Confirm("Send this email?", optional("From" to action.from, "To" to action.mail?.to.orEmpty().joinToString(), "Cc" to action.mail?.cc.orEmpty().joinToString(), "Bcc" to action.mail?.bcc.orEmpty().joinToString(), "Subject" to action.mail?.subject.orEmpty(), "Message" to action.text), "Send", "Don't send")
    is Action.MoveMail -> Card.Confirm("Move this email?", listOf("Email" to nameOf(action.mail), "To the folder" to action.folder?.name.orEmpty()), "Move", "Don't move")
    is Action.DeleteMail -> Card.Confirm("Delete this email?", listOf("Email" to nameOf(action.mail), "Where" to if (action.alsoOnServer) "In MailDaemon and at your mail provider" else "Only in MailDaemon. It stays at your mail provider"), "Delete", "Don't delete")
    is Action.WhereAmI -> Card.Confirm("Tell the AI where you are?", listOf("Location" to "Your position now, once"), "Tell it", "Don't")
    is Action.ShareText -> Card.Confirm("Hand this to ${action.app?.label ?: "another app"}?", listOf("Text" to action.text), "Open it", "Don't")
    is Action.OpenPage -> Card.Confirm("Open this web page?", listOf("Address" to action.address), "Open", "Don't open")
    is Action.Keep -> Card.Confirm("Remember this?", listOf(action.habit.about to action.habit.label), "Remember", "No")
    is Action.Remember -> Card.Confirm("Remember this?", listOf("In the Launcher project's memory" to action.note), "Remember", "No")
    is Action.AddAppointment -> Card.Confirm("Add this to your calendar?", about(action.what) + optional("Repeats" to if (action.what.repeat == Repeat.NEVER) "" else action.what.repeat.words, "Reminder" to action.what.remind?.let { "$it minutes before" }.orEmpty(), "Calendar" to action.calendar?.name.orEmpty()) + overlap(action.overlaps), "Add", "Don't add")
    is Action.ChangeAppointment -> Card.Confirm("Change “${action.old?.title}”?", listOf("Before" to action.old?.let(::whole).orEmpty(), "After" to action.new?.let(::whole).orEmpty()) + series(action.old, action.which) + overlap(action.overlaps) + guests(action.guests), "Change", "Don't change")
    is Action.DeleteAppointment -> Card.Confirm("Delete “${action.old?.title}”?", listOf("What" to action.old?.let(::whole).orEmpty()) + series(action.old, action.which) + guests(action.guests), "Delete", "Don't delete")
    is Action.AnswerInvitation -> Card.Confirm("${action.going.words} “${action.old?.title}”?", listOf("What" to action.old?.let(::whole).orEmpty(), "Then" to "Your calendar's server tells the one who invited you"), action.going.words, "Don't answer")
    is Action.DismissAlarm -> Card.Confirm("Switch this alarm off?", listOf("Alarm" to (action.time?.toString() ?: action.label.ifEmpty { "The next one" })), "Switch off", "Leave it on")
    is Action.SnoozeAlarm -> Card.Confirm("Snooze the alarm?", listOf("Again in" to (action.minutes?.let { "$it minutes" } ?: "As long as your clock app does")), "Snooze", "Don't")
    is Action.PressButton -> Card.Confirm("Press “${action.button}”?", listOf(action.alert?.from.orEmpty() to action.alert?.text.orEmpty(), "App" to action.alert?.app.orEmpty()), "Press it", "Don't")
    is Action.AnswerCall -> Card.Confirm("Pick up the call?", listOf("Then" to "The caller can hear you"), "Pick up", "Don't")
    is Action.EndCall -> Card.Confirm("End the call?", listOf("Call" to "The one that goes on or rings now"), "End it", "Don't")
    is Action.StopTimer -> Card.Confirm(if (action.timers.size == 1) "Stop this timer?" else "Stop these timers?", listOf("Timer" to action.timers.joinToString { nameOf(it) }), "Stop", "Let it run")
    is Action.ClearNotifications -> Card.Confirm("Clear your notifications?", listOf("From" to action.from.ifEmpty { "All apps and people" }), "Clear", "Keep them")
    is Action.OpenNotification -> Card.Confirm("Open this notification?", listOf(action.alert?.from.orEmpty() to action.alert?.text.orEmpty(), "App" to action.alert?.app.orEmpty()), "Open", "Don't open")
    is Action.SnoozeNotification -> Card.Confirm("Hide this notification for ${length(action.minutes * 60)}?", listOf(action.alert?.from.orEmpty() to action.alert?.text.orEmpty(), "App" to action.alert?.app.orEmpty()), "Hide it", "Don't")
    is Action.CopyText -> Card.Confirm("Copy this?", listOf("Text" to action.text, "Then" to "It replaces what you copied before"), "Copy", "Don't")
    is Action.UseAppTool -> Card.Confirm("${action.tool.title}?", shown(action.values) + ("App" to action.tool.app.label), "Yes", "No")
    is Action.AskAgent -> Card.Confirm("Give this to your agent?", pictures(action.pictures.size) + listOf("On your server" to action.text) + fromNowOn("Your agent", action.about, action.asks), "Give it", "Don't")
    is Action.TellModel -> Card.Confirm("Give this to your AI?", listOf("On your server" to action.text) + fromNowOn("Your AI", action.about, action.asks), "Give it", "Don't")
    else -> Card.Confirm("Do this?", listOf("What" to doing(action)), "Yes", "No")
}

/** The question before [action] as it is read aloud. The number of someone with a name takes long to read, and is on the screen. */
fun spoken(action: Action): String {
    val to = when (action) { is Action.Call -> action.to; is Action.SendText -> action.to; is Action.WriteInApp -> action.to; else -> null }
    val card = question(action)
    return (listOf(card.title) + card.details.map { (label, value) -> if (label == to?.name) value.removeSuffix(to.number).trimEnd(',', ' ') else value }).filter(String::isNotEmpty).joinToString(" ")
}

/** The [values] for another app, as a person can check them. An id says nothing to anyone, and always comes with a name. */
private fun shown(values: Map<String, String>) = values.filterKeys { !it.endsWith("_id") }.map { (name, value) -> name.replace('_', ' ').replaceFirstChar(Char::uppercase) to value.ifEmpty { "(nothing)" } }

private fun about(one: Appointment) = optional("What" to one.title, "When" to whenIs(one), "Where" to one.place, "Notes" to one.notes)

private fun whole(one: Appointment) = about(one).joinToString(", ") { it.second }

private fun series(one: Appointment?, which: Which?) = if (one?.series == true) optional("Which" to which?.words.orEmpty()) else emptyList()

private fun overlap(with: List<Appointment>) = optional("At the same time" to with.joinToString { "${it.title}, ${whenIs(it)}" })

private fun guests(count: Int) = optional("Others" to when (count) { 0 -> ""; 1 -> "One other person may get a message about it"; else -> "$count others may get a message about it" })

private fun optional(vararg details: Pair<String, String>) = details.filter { it.second.isNotEmpty() }

private fun all(people: List<Person>) = people.joinToString { if (it.name == it.number) it.name else "${it.name} (${it.number})" }

private fun formOf(form: ContactForm) = optional("Name" to form.name, "Number" to form.number, "Email" to form.email)

private fun nameOf(mail: Mail?) = "${mail?.subject}, from ${mail?.from}"

private fun nameOf(app: Messenger?) = app?.label ?: "a messenger app"

private fun sim(sim: Sim?) = if (sim == null) emptyList() else listOf("SIM card" to sim.name + if (sim.roaming) ", abroad now: it may cost more" else "")

private fun pictures(count: Int) = optional("Pictures" to when (count) { 0 -> ""; 1 -> "One, of the email"; else -> "$count, of the email" })

/** A yes counts for the whole chat, so that has to be said with the question. */
private fun fromNowOn(who: String, about: Domain?, asks: Asks): List<Pair<String, String>> {
    if (about == null) return emptyList()
    return when (asks) {
        Asks.EVERY_TIME -> emptyList()
        Asks.ONCE_PER_PART -> listOf("In this chat" to "$who may then read more of your ${about.name.lowercase()} without asking again.")
        Asks.ONCE_PER_CHAT -> listOf("In this chat" to "$who may then read anything on the phone that you allowed the launcher, without asking again.")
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
    is Action.CallInApp -> "Calling ${action.to.name} in ${action.way?.app?.label}"
    is Action.AnswerCall -> "Picking up"
    is Action.EndCall -> "Call ended"
    is Action.CallVoicemail -> "Calling your voicemail"
    is Action.WriteInApp -> if (action.app == Messenger.SIGNAL) "Your words are copied. Paste them in Signal and press Send." else "Ready in ${nameOf(action.app)}. Press Send there."
    is Action.WriteGroup -> "Ready in your messages app. Press Send there."
    is Action.SendFile -> "Opening ${action.app.label}. Choose there who gets it."
    is Action.WriteEmail -> "Ready in ${action.app?.label}. Check the sender and press Send there."
    is Action.ReadMail -> "Reading your mail notifications"
    is Action.OpenMail -> "Opening ${action.app?.label ?: "your mail app"}"
    is Action.FindContact -> "Looking in your contacts"
    is Action.AddContact -> if (action.into.isEmpty()) "Ready in your contacts app. Press Save there." else "Pick ${action.into} in your contacts app, then press Save."
    is Action.ChangeContact -> "Pick ${action.form.name} in your contacts app, then press Save."
    is Action.Prefer, is Action.Keep -> "I'll remember that"
    is Action.Timer -> length(action.seconds) + ", starting now"
    is Action.Alarm -> "Alarm set for %02d:%02d".format(action.hour, action.minute) + if (action.days.isEmpty()) "" else ", every " + action.days.joinToString { DayOfWeek.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
    is Action.Navigate -> "Opening the way to ${action.place}"
    is Action.Play -> "Asking ${action.app?.let(App::label) ?: "your music app"} for “${action.what}”"
    is Action.SearchWeb -> "Searching the web for “${action.words}”"
    is Action.ShowPlace -> "Looking for ${action.place} on the map"
    is Action.WhereAmI -> "Finding out where you are"
    is Action.PressMedia -> "Told your music app: ${action.key.name.lowercase()}"
    is Action.NowPlaying -> "Looking at what plays"
    is Action.ChooseOutput -> "Choose the speaker or headphones there"
    is Action.Ring -> "Ringer: ${action.mode.name.lowercase()}"
    is Action.Quiet -> if (action.on) "Do not disturb is on" + (action.minutes?.let { " for ${length(it * 60)}" } ?: "") else "Do not disturb is off"
    is Action.Rotation -> if (action.auto) "The screen turns with the phone" else "The screen stays upright"
    is Action.ScreenTimeout -> "The screen goes off after ${length(action.seconds)}"
    is Action.PhoneStatus -> "Looking at the phone"
    is Action.GiveFile -> "Reading the file"
    is Action.OpenCamera -> "Opening the camera"
    is Action.CopyText -> "Copied"
    is Action.SaveText -> "Saved as ${action.name}"
    is Action.SearchMail, is Action.ReadWholeMail -> "Reading your mail"
    is Action.SendMail -> "Email sent"
    is Action.MoveMail -> "Moved to ${action.folder?.name}"
    is Action.DeleteMail -> "Email deleted"
    is Action.ShareText -> "Opening ${action.app?.label ?: "your app"}. Finish it there."
    is Action.OpenPage -> "Opening the page"
    is Action.AboutApp -> "Opening Android's page about ${action.app.label}"
    is Action.PreferApp -> "I'll remember that"
    is Action.Volume -> "Volume at ${action.percent}%"
    is Action.Brightness -> "Brightness at ${action.percent}%"
    is Action.Torch -> if (action.on) "Torch on" else "Torch off"
    is Action.OpenSettings -> "Opening that page in Android's settings. Apps can't switch it, so tap it there."
    is Action.UseTheme -> "Theme changed"
    is Action.Announce -> when (action.who) { SayWho.ALWAYS -> "I'll always say who calls"; SayWho.HEADSET -> "I'll say who calls with a headset only"; SayWho.NEVER -> "I won't say who calls" }
    is Action.Translate -> "Translating"
    is Action.Remember -> "I'll remember that"
    is Action.ReadTexts -> "Reading your messages"
    is Action.ReadNotifications -> "Reading your notifications"
    is Action.ClearNotifications -> "Notifications cleared"
    is Action.Reply -> "Reply handed to ${action.to.app}"
    is Action.ReadCalendar -> "Looking at your calendar"
    is Action.AddAppointment -> "It's in your calendar"
    is Action.FindAppointment, is Action.FindFreeTime -> "Looking through your calendar"
    is Action.ChangeAppointment -> "Your calendar is changed"
    is Action.DeleteAppointment -> "It's deleted from your calendar"
    is Action.AnswerInvitation -> "Your answer is in the calendar"
    is Action.EndConversation -> "Goodbye"
    is Action.SeeTimers -> "Looking at your timers and alarms"
    is Action.DismissAlarm -> "Asked your clock app to switch it off"
    is Action.SnoozeAlarm -> "Asked your clock app to ring again later"
    is Action.StopTimer -> action.timers.joinToString(" ") { "Your ${nameOf(it)} is stopped." }.removeSuffix(".")
    is Action.ShowAlarms -> "Opening your alarms"
    is Action.PressButton -> "Pressed ${action.button}"
    is Action.OpenNotification -> "Opening the notification"
    is Action.SnoozeNotification -> "It comes back in ${length(action.minutes * 60)}"
    is Action.RecentCalls -> "Looking at your calls"
    is Action.ListCalendars -> "Looking at your calendars"
    is Action.UseAppTool -> "${action.tool.title}, in ${action.tool.app.label}"
    is Action.SearchTools -> "Looking at what the phone can do"
    is Action.FindApp -> "Looking through your apps"
    is Action.SearchKnowledge -> "Searching Knowledge"
    is Action.AskAgent -> "Your agent is working on it"
    is Action.TellModel -> "Your AI is reading it"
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
