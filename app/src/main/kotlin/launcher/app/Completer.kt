package launcher.app

import launcher.communication.nameOf
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.AppKind
import launcher.contracts.Appointment
import launcher.contracts.ContactForm
import launcher.contracts.FileKind
import launcher.contracts.Habit
import launcher.contracts.Mail
import launcher.contracts.MailAccount
import launcher.contracts.MailFolder
import launcher.contracts.Learns
import launcher.contracts.Messenger
import launcher.contracts.NewMail
import launcher.contracts.Option
import launcher.contracts.OwnCalendar
import launcher.contracts.Person
import launcher.contracts.PickedFile
import launcher.contracts.Preference
import launcher.contracts.Problem
import launcher.contracts.RunningTimer
import launcher.contracts.Sim
import launcher.contracts.Use
import launcher.contracts.Which

/** Fills in what a wish leaves open: the number, the SIM card, the app, the calendar and the language. After that nothing about it changes any more, so a yes is to exactly that. */
class Completer(private val modules: Modules, private val phone: Phone, private val decider: Decider, private val reading: Reading, private val upkeep: Upkeep, private val shelf: Shelf, private val documents: KnowledgeKeeper) {

    suspend fun complete(action: Action, aloud: Boolean): Action = when (action) {
        is Action.Call -> person(action.to, aloud).let { to -> action.copy(to = to, sim = simForCall(to, action.simSaid, aloud), warning = modules.calls.use { it.warning() }) }
        is Action.CallInApp -> appCall(action, aloud)
        is Action.CallVoicemail -> action.copy(sim = simForCall(Person("your voicemail", "voicemail"), action.simSaid, aloud))
        is Action.SendText -> person(action.to, aloud).let { to -> translated(action.text, action.language).let { (text, original) -> action.copy(to = to, text = text, original = original, sim = simForText(to, action.simSaid, aloud), parts = modules.texts.use { it.parts(text) }) } }
        is Action.WriteGroup -> action.copy(to = action.to.map { person(it, aloud) })
        is Action.SendFile -> action.copy(file = pick(action.kind))
        is Action.WriteEmail -> email(action, aloud)
        is Action.SearchMail -> if (action.accountSaid.isEmpty()) action else action.copy(wanted = action.wanted.copy(account = mailAccount(action.accountSaid, aloud).id))
        is Action.SendMail -> if (action.answers.isEmpty()) newMail(action, aloud) else mailReply(action)
        is Action.MoveMail -> { phone.need(Access.MAILDROID); shelf.get<Mail>(action.id).let { mail -> action.copy(mail = mail, folder = folder(mail, action.folderSaid, aloud)) } }
        is Action.DeleteMail -> { phone.need(Access.MAILDROID); action.copy(mail = shelf.get<Mail>(action.id)) }
        is Action.ReadWholeMail -> reading.wholeMail(action)
        is Action.GiveFile -> action.copy(file = pick(action.kind))
        is Action.Navigate -> route(action, aloud)
        is Action.PreferApp -> app(action.kind, action.appSaid, aloud)?.let { Action.Keep(Habit("app:${action.kind.name}", "Your app for ${action.kind.label}", it.id, it.label)) } ?: throw Problem("There is no app for ${action.kind.label} on this phone.")
        is Action.OpenMail -> action.copy(app = mailApp(action.appSaid, aloud))
        is Action.AddContact -> newContact(action.form, aloud)
        is Action.ChangeContact -> changedContact(action.form, aloud)
        is Action.Prefer -> preferred(action, aloud)
        is Action.Remember -> remembered(action)
        is Action.UseServerTool -> action.copy(tool = modules.toolServers.use { it.current(action.tool) })
        is Action.SearchKnowledge -> action.copy(found = documents.find(action))
        is Action.WriteInApp -> person(action.to, aloud).let { to -> messenger(action.app, to, aloud).let { app -> translated(action.text, action.language).let { (text, original) -> action.copy(to = to, app = app, text = text, original = original) } } }
        is Action.Reply -> messageFrom(action.to).let { to -> translated(action.text, action.language).let { (text, original) -> action.copy(to = to, text = text, original = original) } }
        is Action.AddAppointment -> action.copy(calendar = calendarToFill(action.said, aloud), overlaps = reading.overlaps(action.what))
        is Action.ChangeAppointment -> appointment(action.id).let { old -> modules.calendar.use { it.edited(old, action.edit) }.let { new -> action.copy(old = old, new = new, which = which(old, action.which, aloud), guests = modules.calendar.use { it.guests(old) }, overlaps = reading.overlaps(new)) } }
        is Action.DeleteAppointment -> appointment(action.id).let { old -> action.copy(old = old, which = which(old, action.which, aloud), guests = modules.calendar.use { it.guests(old) }) }
        is Action.AnswerInvitation -> action.copy(old = appointment(action.id))
        is Action.StopTimer -> action.copy(timers = timersToStop(action, aloud))
        is Action.PressButton -> alert(action.of).let { alert -> action.copy(alert = alert, button = alert.buttons.find { it.equals(action.button.trim(), ignoreCase = true) } ?: throw Problem("That notification has no such button. It has: ${alert.buttons.joinToString().ifEmpty { "none" }}.", secret = true)) }
        is Action.OpenNotification -> action.copy(alert = alert(action.of))
        is Action.SnoozeNotification -> action.copy(alert = alert(action.of))
        else -> action
    }

    suspend fun translate(text: String, language: String): String {
        upkeep.needModel(Use.CHAT)
        val request = modules.translator.use { it.request(text, language) }
        val reply = modules.router.use { router -> router.ask(Use.CHAT) { it.answer(request, emptyList()) } }
        return modules.translator.use { it.read(text, reply) }
    }

    /** Those that ring, or else the one that is meant. */
    private suspend fun timersToStop(action: Action.StopTimer, aloud: Boolean): List<RunningTimer> {
        val now = System.currentTimeMillis()
        val active = modules.timers.use { it.active(now) }
        if (active.isEmpty()) throw Problem("The launcher has no timer that runs. A timer that you set in your clock app can only be stopped there.")
        if (action.all || action.said.isEmpty() && active.first().ends <= now) return active
        val end = decider.one("Which timer?", "", "", active.map { Option(it.ends.toString(), nameOf(it).replaceFirstChar(Char::uppercase)) }, aloud, action.said).id
        return active.filter { it.ends.toString() == end }
    }

    /** [text] as it is sent, and as it was said when that is something else. */
    private suspend fun translated(text: String, language: String): Pair<String, String> = if (language.isEmpty()) text to "" else translate(text, language) to text

    /** The number of [said], who may also be "my wife" once the launcher knows who that is. */
    private suspend fun person(said: Person, aloud: Boolean): Person {
        val wanted = Person(realName(said.name))
        if (wanted.name.any(Char::isLetter)) phone.need(Access.CONTACTS)
        val found = modules.contacts.use { it.find(wanted.name) }
        if (found.isEmpty()) throw Problem("There is nobody called ${wanted.name} in your contacts.")
        // Which number is the usual one says nothing about which of two people is meant.
        val usual = found.find(Person::usual)?.takeIf { found.distinctBy(Person::name).size == 1 }
        val number = decider.one("Which ${wanted.name}?", "number:${wanted.name.lowercase()}", "Number of ${wanted.name}", found.map { Option(it.number, "${it.name}, ${it.kind} ending ${it.number.takeLast(4)}") }, aloud, usual = usual?.number).id
        return found.first { it.number == number }
    }

    private fun realName(said: String): String = said.lowercase().removePrefix("my ").trim().let { who -> modules.settings.use { it.read() }.habits.find { it.key == "relation:$who" }?.id ?: said }

    private suspend fun appCall(action: Action.CallInApp, aloud: Boolean): Action {
        phone.need(Access.CONTACTS)
        val kind = if (action.video) "video call" else "call"
        val ways = modules.contacts.use { it.appCalls(realName(action.to.name)) }.filter { it.video == action.video }.distinctBy { it.person to it.app }
        if (ways.isEmpty()) throw Problem("No app on this phone offers a $kind with ${action.to.name}.")
        val row = decider.one("Which app for the $kind?", "$kind:${action.to.name.lowercase()}", "App for a $kind with ${action.to.name}", ways.map { Option("${it.app.id} ${it.person}", "${it.app.label}, ${it.person}") }, aloud, action.appSaid).id
        return ways.first { "${it.app.id} ${it.person}" == row }.let { action.copy(to = Person(it.person), way = it) }
    }

    private suspend fun pick(kind: FileKind): PickedFile = phone.pick(kind, modules.files.use { it.placeForPhoto() })?.let { file -> modules.files.use { it.about(file) } } ?: throw Problem("OK, no file then.")

    private suspend fun email(action: Action.WriteEmail, aloud: Boolean): Action {
        val whole = action.copy(to = action.to.map { address(it, aloud) }, cc = action.cc.map { address(it, aloud) }, bcc = action.bcc.map { address(it, aloud) }, app = mailApp(action.appSaid, aloud))
        return if (action.withFile) whole.copy(file = pick(FileKind.FILE)) else whole
    }

    private suspend fun mailAccount(said: String, aloud: Boolean): MailAccount {
        phone.need(Access.MAILDROID)
        val all = modules.maildroid.useAside { it.accounts() }
        if (all.isEmpty()) throw Problem("MailDaemon has no mail account yet.")
        val id = decider.one("Which mail account?", "mail account", "Account for new emails", all.map { Option(it.id, "${it.name}, ${it.address}") }, aloud, said).id
        return all.first { it.id == id }
    }

    private suspend fun newMail(action: Action.SendMail, aloud: Boolean): Action {
        val from = mailAccount(action.accountSaid, aloud)
        suspend fun all(people: List<Person>) = people.map { address(it, aloud).number }
        return action.copy(mail = NewMail(from.id, all(action.to), all(action.cc), all(action.bcc), action.subject, action.text), from = from.address)
    }

    /** A reply goes out from the account that the mail came to. */
    private suspend fun mailReply(action: Action.SendMail): Action {
        phone.need(Access.MAILDROID)
        val old = shelf.get<Mail>(action.answers)
        val to = modules.maildroid.useAside { it.read(old) }.replyTo
        val from = modules.maildroid.useAside { it.accounts() }.find { it.id == old.account }?.address.orEmpty()
        val subject = if (old.subject.startsWith("Re:", ignoreCase = true)) old.subject else "Re: ${old.subject}"
        return action.copy(mail = NewMail(old.account, listOf(to), emptyList(), emptyList(), subject, action.text, answers = old.id), from = from)
    }

    private suspend fun folder(mail: Mail, said: String, aloud: Boolean): MailFolder {
        val all = modules.maildroid.useAside { it.folders(mail.account) }
        val id = decider.one("Which folder?", "", "", all.map { Option(it.id, it.name) }, aloud, said).id
        return all.first { it.id == id }
    }

    /** The whole address: "home" once the launcher knows where that is, or where the person lives who is meant. */
    private suspend fun route(action: Action.Navigate, aloud: Boolean): Action {
        val place = if (action.person.isEmpty()) modules.settings.use { it.read() }.habits.find { it.key == "place:${action.place.lowercase().trim()}" }?.id ?: action.place else home(realName(action.person), aloud)
        return action.copy(place = place, app = app(AppKind.MAPS, action.appSaid, aloud))
    }

    private suspend fun home(name: String, aloud: Boolean): String {
        phone.need(Access.CONTACTS)
        val homes = modules.contacts.use { it.homes(name) }
        if (homes.isEmpty()) throw Problem("There is no address for $name in your contacts.")
        return decider.one("Which address of $name?", "home:${name.lowercase()}", "Address of $name", homes.map { Option(it.number, "${it.name}, ${it.number}") }, aloud).id
    }

    private suspend fun address(said: Person, aloud: Boolean): Person {
        val name = realName(said.name)
        if ('@' !in name) phone.need(Access.CONTACTS)
        val found = modules.contacts.use { it.addresses(name) }
        if (found.isEmpty()) throw Problem("There is no email address for $name in your contacts.")
        val address = decider.one("Which address for $name?", "address:${name.lowercase()}", "Email address of $name", found.map { Option(it.number, "${it.name}, ${it.number}") }, aloud).id
        return found.first { it.number == address }
    }

    private suspend fun mailApp(said: String, aloud: Boolean): App = app(AppKind.MAIL, said, aloud) ?: throw Problem("There is no mail app on this phone.")

    /** The app of this [kind] that is called [said], or that the person uses for it; null when there is none that shows itself. */
    suspend fun app(kind: AppKind, said: String, aloud: Boolean): App? {
        val apps = modules.links.use { it.appsFor(modules.catalogue.use { all -> all.sample(kind) }) }
        if (apps.isEmpty()) return null
        return decider.one("Which app for ${kind.label}?", "app:${kind.name}", "Your app for ${kind.label}", apps.map { Option(it.id, it.label) }, aloud, said).let { App(it.id, it.label) }
    }

    /** Someone who may be in the contacts already is shown first, so that there won't be two of them. */
    private suspend fun newContact(form: ContactForm, aloud: Boolean): Action {
        val alike = if (phone.allow(Access.CONTACTS)) modules.contacts.use { it.alike(form) } else emptyList()
        if (alike.isEmpty()) return Action.AddContact(form)
        val first = alike.first()
        val title = if (first.has.isEmpty()) "${first.name} is in your contacts already. Is that who you mean?" else "${first.name} has ${first.has} already. What now?"
        val into = decider.one(title, "", "", listOf(Option("", "Make a new contact")) + alike.map { Option(it.name, "Add it to ${it.name}") }, aloud).id
        return if (into.isEmpty()) Action.AddContact(form) else changed(form.copy(name = into))
    }

    private suspend fun changedContact(form: ContactForm, aloud: Boolean): Action {
        phone.need(Access.CONTACTS)
        val name = realName(form.name)
        val found = modules.contacts.use { it.about(name) }
        if (found.isEmpty()) throw Problem("There is nobody called $name in your contacts.")
        return changed(form.copy(name = decider.one("Which $name?", "", "", found.map { Option(it.name, it.name) }, aloud).id))
    }

    /** What isn't there yet goes to [form]'s person, who is in the contacts. */
    private fun changed(form: ContactForm): Action {
        if (form.number.isEmpty() && form.email.isEmpty()) throw Problem("Say which number or email address to add to ${form.name}.")
        if (modules.contacts.use { it.alike(form) }.any { it.name == form.name && it.has.isNotEmpty() } && (form.number.isEmpty() || form.email.isEmpty())) throw Problem("${form.name} has that already.")
        return Action.ChangeContact(form)
    }

    /** The person chose whether an agent may keep something by itself. */
    private fun remembered(action: Action.Remember): Action {
        val learns = modules.settings.use { it.read() }.learns
        if (learns == Learns.WHEN_ASKED && !action.asked) throw Problem("The user wants you to remember only what they ask you to. Don't try again.")
        return action.copy(ask = learns == Learns.ASK)
    }

    /** Finds out what exactly is to be remembered for a person. */
    private suspend fun preferred(action: Action.Prefer, aloud: Boolean): Action {
        val name = realName(action.person.name)
        if (action.what == Preference.NUMBER) {
            phone.need(Access.CONTACTS)
            val numbers = modules.contacts.use { it.find(name) }
            val end = action.value.filter(Char::isDigit)
            val number = numbers.filter { if (end.isEmpty()) it.kind.contains(action.value, ignoreCase = true) else it.number.endsWith(end) }.singleOrNull() ?: throw Problem("Say which number of $name you mean. There is: ${numbers.joinToString { "${it.kind} ${it.number}" }.ifEmpty { "none" }}.", secret = true)
            return Action.Keep(Habit("number:${name.lowercase()}", "Number of $name", number.number, "${number.name}, ${number.kind} ending ${number.number.takeLast(4)}"))
        }
        val to = person(Person(name), aloud)
        return Action.Keep(when (action.what) {
            Preference.SIM_FOR_CALLS -> simHabit("calls", to, action.value)
            Preference.SIM_FOR_TEXTS -> simHabit("texts", to, action.value)
            else -> Messenger.entries.find { it.label.equals(action.value.trim(), ignoreCase = true) }?.let { Habit("messenger:${to.number}", "App for messages to ${to.name}", it.name, it.label) } ?: throw Problem("The launcher can only remember ${Messenger.entries.joinToString { it.label }}.")
        })
    }

    private suspend fun simHabit(uses: String, to: Person, said: String): Habit {
        phone.need(Access.SIM_CARDS)
        val all = modules.sims.use { it.all() }
        val sim = all.singleOrNull { it.name.contains(said.trim(), ignoreCase = true) } ?: throw Problem("Say which SIM card. There is: ${all.joinToString { it.name }}.", secret = true)
        return Habit("sim for $uses:${to.number}", "SIM card for $uses to ${to.name}", "${sim.id}", sim.name)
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

    /** The appointment that is called [id] in this chat, as long as nobody changed it since, in a calendar that can be written to. */
    private suspend fun appointment(id: String): Appointment {
        phone.need(Access.CALENDAR)
        phone.need(Access.CHANGE_CALENDAR)
        val old = shelf.get<Appointment>(id)
        if (modules.calendar.use { it.again(old) } == null) throw Problem("“${old.title}” has changed since. Look it up again.")
        val calendar = modules.calendar.use { it.all() }.find { it.id == old.calendar }
        if (calendar?.writable != true) throw Problem("“${old.title}” is in ${calendar?.name ?: "a calendar"} that can only be read.")
        return old
    }

    /** Which of the series that [old] is one of. */
    private suspend fun which(old: Appointment, said: Which?, aloud: Boolean): Which = if (!old.series) Which.THIS else said ?: Which.valueOf(decider.one("“${old.title}” repeats. Which one?", "", "", Which.entries.map { Option(it.name, it.words) }, aloud).id)

    /** The notification called [of] in this chat, or the newest one from the person or app with that name. */
    private suspend fun alert(of: String): Alert = shelf.find(of) as? Alert ?: reading.alerts(of).firstOrNull() ?: throw Problem("No notification from $of is waiting.")

    /** The newest message from [person] that can be replied to. */
    private suspend fun messageFrom(alert: Alert): Alert = shelf.find(alert.from) as? Alert ?: (if (alert.mail) reading.mails(alert.from) else reading.alerts(alert.from)).find { it.canReply } ?: throw Problem("No message from ${alert.from} is waiting that can be replied to.")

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
