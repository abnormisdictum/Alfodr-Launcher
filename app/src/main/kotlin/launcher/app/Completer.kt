package launcher.app

import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.Messenger
import launcher.contracts.Option
import launcher.contracts.OwnCalendar
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.Sim
import launcher.contracts.Use

/** Fills in what a wish leaves open: the number, the SIM card, the app, the calendar and the language. After that nothing about it changes any more, so a yes is to exactly that. */
class Completer(private val modules: Modules, private val phone: Phone, private val decider: Decider, private val reading: Reading, private val upkeep: Upkeep) {

    suspend fun complete(action: Action, aloud: Boolean): Action = when (action) {
        is Action.Call -> person(action.to, aloud).let { to -> action.copy(to = to, sim = simForCall(to, action.simSaid, aloud)) }
        is Action.SendText -> person(action.to, aloud).let { to -> translated(action.text, action.language).let { (text, original) -> action.copy(to = to, text = text, original = original, sim = simForText(to, action.simSaid, aloud)) } }
        is Action.WriteInApp -> person(action.to, aloud).let { to -> messenger(action.app, to, aloud).let { app -> translated(action.text, action.language).let { (text, original) -> action.copy(to = to, app = app, text = text, original = original) } } }
        is Action.Reply -> messageFrom(action.to.from).let { to -> translated(action.text, action.language).let { (text, original) -> action.copy(to = to, text = text, original = original) } }
        is Action.AddAppointment -> action.copy(calendar = calendarToFill(action.said, aloud))
        else -> action
    }

    suspend fun translate(text: String, language: String): String {
        upkeep.needModel(Use.CHAT)
        val request = modules.translator.use { it.request(text, language) }
        val reply = modules.router.use { router -> router.ask(Use.CHAT) { it.answer(request, emptyList()) } }
        return modules.translator.use { it.read(text, reply) }
    }

    /** [text] as it is sent, and as it was said when that is something else. */
    private suspend fun translated(text: String, language: String): Pair<String, String> = if (language.isEmpty()) text to "" else translate(text, language) to text

    private suspend fun person(wanted: Person, aloud: Boolean): Person {
        if (wanted.name.any(Char::isLetter)) phone.need(Access.CONTACTS)
        val found = modules.contacts.use { it.find(wanted.name) }
        if (found.isEmpty()) throw Problem("There is nobody called ${wanted.name} in your contacts.")
        // Which number is the usual one says nothing about which of two people is meant.
        val usual = found.find(Person::usual)?.takeIf { found.distinctBy(Person::name).size == 1 }
        val number = decider.one("Which ${wanted.name}?", "number:${wanted.name.lowercase()}", "Number of ${wanted.name}", found.map { Option(it.number, "${it.name}, ${it.kind} ending ${it.number.takeLast(4)}") }, aloud, usual = usual?.number).id
        return found.first { it.number == number }
    }

    private suspend fun simForCall(to: Person, said: String, aloud: Boolean) = sim("calls", to, said, aloud) { modules.sims.use { it.usualForCalls() } }

    /** An answer goes out from the SIM card that the last text came to, when the launcher can see that. */
    private suspend fun simForText(to: Person, said: String, aloud: Boolean) = sim("texts", to, said, aloud) { reading.simOfLastText(to) ?: modules.sims.use { it.usualForTexts() } }

    /** The SIM card for these [uses], or none when there is only one, or when Android may choose because the launcher can't see them. */
    private suspend fun sim(uses: String, to: Person, said: String, aloud: Boolean, usual: () -> Int?): Sim? {
        if (said.isEmpty() && (!modules.sims.use { it.several() } || !phone.allow(Access.SIM_CARDS))) return null
        phone.need(Access.SIM_CARDS)
        val all = modules.sims.use { it.all() }
        if (said.isEmpty() && all.size < 2) return null
        val id = decider.one("Which SIM card for ${to.name}?", "sim for $uses:${to.number}", "SIM card for $uses to ${to.name}", all.map { Option("${it.id}", it.name) }, aloud, said, usual()?.toString()).id
        return all.first { "${it.id}" == id }
    }

    /** The app that was asked for, or one that is on this phone. */
    private suspend fun messenger(wanted: Messenger?, to: Person, aloud: Boolean): Messenger {
        val installed = modules.scanner.use { it.apps() }.map { it.id }
        val there = Messenger.entries.filter { it.app in installed }
        if (wanted != null) return wanted.takeIf { it in there } ?: throw Problem("${wanted.label} isn't on this phone.")
        if (there.isEmpty()) throw Problem("There is no messenger app on this phone that takes a message. A text message (SMS) may do.")
        return Messenger.valueOf(decider.one("Which app for ${to.name}?", "messenger:${to.number}", "App for messages to ${to.name}", there.map { Option(it.name, it.label) }, aloud).id)
    }

    /** The newest message from [person] that can be replied to. */
    private suspend fun messageFrom(person: String): Alert = reading.alerts(person).find { it.canReply } ?: throw Problem("No message from $person is waiting that can be replied to.")

    /** The calendar called [said], or else the one that new appointments go to: that is asked for once and kept. */
    private suspend fun calendarToFill(said: String, aloud: Boolean): OwnCalendar {
        phone.need(Access.CALENDAR)
        phone.need(Access.CHANGE_CALENDAR)
        val fit = reading.calendars().filter { it.writable }
        if (fit.isEmpty()) throw Problem("There is no calendar on this phone that the launcher can add to. See Settings, Calendars.")
        val chosen = modules.settings.use { it.read() }.calendarToFill
        val id = decider.one("Which calendar do new events go to?", "", "", fit.map { Option("${it.id}", "${it.name}, ${it.source}") }, aloud, said, chosen?.toString()).id
        return fit.first { "${it.id}" == id }.also { if (chosen == null && said.isEmpty()) upkeep.choose { choices -> choices.copy(calendarToFill = it.id) } }
    }
}
