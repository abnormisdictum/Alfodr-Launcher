package launcher.app

import android.text.format.DateUtils
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import launcher.communication.agenda
import launcher.communication.freeTimes
import launcher.communication.moment
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.AppKind
import launcher.contracts.Appointment
import launcher.contracts.Arrived
import launcher.contracts.Attachment
import launcher.contracts.CallKind
import launcher.contracts.Days
import launcher.contracts.Gap
import launcher.contracts.Mail
import launcher.contracts.MailSearch
import launcher.contracts.OwnCalendar
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.WholeMail

/** Reads what is on the phone, and tells it in words. Login codes are hidden here, before anything else sees them. */
class Reading(private val modules: Modules, private val phone: Phone, private val shelf: Shelf) {

    suspend fun texts(asked: Action.ReadTexts): String {
        phone.need(Access.READ_TEXTS)
        val named = modules.texts.use { it.latest(System.currentTimeMillis() - asked.days * DateUtils.DAY_IN_MILLIS) }.map { text -> text.copy(from = nameOf(text.from), text = modules.security.use { it.hideCodes(text.text) }) }
        val wanted = named.filter { it.from.contains(asked.from.trim(), ignoreCase = true) && it.text.contains(asked.words.trim(), ignoreCase = true) }.take(MOST)
        return if (wanted.isEmpty()) "No such texts in the last ${asked.days} days." else told(wanted)
    }

    /** The SIM card that the last text from [person] came to, if the launcher may see that. */
    fun simOfLastText(person: Person): Int? =
        if (Access.READ_TEXTS in phone.granted) modules.texts.use { it.latest(lately()) }.find { it.sim != null && sameNumber(it.from, person.number) }?.sim else null

    suspend fun notifications(from: String): String = told(alerts(from), "No notifications are waiting.")

    suspend fun mail(from: String): String = told(mails(from), "No mail notifications are waiting. The inbox itself can't be read from here.")

    /** What waits from mail apps. Not all of them say that it is mail, so their names count too. */
    suspend fun mails(from: String): List<Alert> {
        val apps = modules.links.use { it.appsFor(modules.catalogue.use { all -> all.sample(AppKind.MAIL) }) }.map(App::label)
        return alerts(from).filter { it.mail || it.app in apps }
    }

    suspend fun foundMail(wanted: MailSearch): String {
        phone.need(Access.MAILDROID)
        val accounts = modules.maildroid.useAside { it.accounts() }
        val lines = modules.maildroid.useAside { it.search(wanted) }.map { mail ->
            val account = accounts.find { it.id == mail.account }?.takeIf { accounts.size > 1 }?.let { ", to ${it.address}" }.orEmpty()
            modules.security.use { it.hideCodes(oneLine(Arrived("${mail.from}$account", "${mail.subject}. ${mail.start}", mail.at))) } + (if (mail.unread) " (unread)" else "") + (if (mail.hasFiles) " (with files)" else "") + shelf.mark("mail", mail)
        }
        return if (lines.isEmpty()) "No mail fits." else lines.joinToString("\n") + "\nThese are only the first words. read_mail gives all of a mail, by its id."
    }

    /** [asked] with what the mail says. An agent also gets pictures of a mail that is only a web page, if the person switched that on. A login code can't be hidden in a picture, so a mail with one is only told in words. */
    suspend fun wholeMail(asked: Action.ReadWholeMail): Action.ReadWholeMail {
        phone.need(Access.MAILDROID)
        val mail = shelf.get<Mail>(asked.id)
        val whole = modules.maildroid.useAside { it.read(mail) }
        val said = inWords(mail, whole)
        val text = modules.security.use { it.hideCodes(said) }
        if (!whole.isPage || Access.MAIL_PICTURES !in phone.granted || modules.settings.use { it.read() }.agent == null) return asked.copy(text = text)
        if (text != said) return asked.copy(text = "$text\n(There are no pictures of this mail, because it has a login code.)")
        return try {
            asked.copy(text = "$text\n(This mail is a web page. Pictures of it, from the top down, come with this message.)", pictures = picturesOf(mail))
        } catch (none: Problem) {
            asked.copy(text = "$text\n(This mail is a web page, and there is no picture of it. ${none.message})")
        }
    }

    private suspend fun picturesOf(mail: Mail): List<Attachment> = modules.maildroid.useAside { it.pictures(mail) }.ifEmpty { throw Problem("Maildroid gave none.") }

    private fun inWords(mail: Mail, whole: WholeMail): String =
        listOf("From: ${mail.from} <${mail.fromAddress}>", "To: ${whole.to.joinToString()}", "Subject: ${mail.subject}", if (whole.files.isEmpty()) "" else "Files: ${whole.files.joinToString()}", whole.text.ifBlank { "(Maildroid found no text in this mail.)" }, if (whole.cut) "(The rest is left out.)" else "").filter(String::isNotEmpty).joinToString("\n")

    suspend fun place(): String {
        phone.need(Access.LOCATION)
        val here = modules.location.use { it.now() }
        return "The phone is at ${here.latitude}, ${here.longitude}, give or take ${here.metres} metres, as of ${DateUtils.getRelativeTimeSpanString(here.at)}."
    }

    suspend fun playing(): String {
        phone.need(Access.NOTIFICATIONS)
        return modules.media.use { it.now() }.joinToString("\n").ifEmpty { "Nothing plays now." }
    }

    fun status(): String = (modules.phoneStatus.use { it.lines() } + if (Access.SIM_CARDS in phone.granted) listOf("SIM cards: " + modules.sims.use { it.all() }.joinToString { it.name }.ifEmpty { "none" }) else emptyList()).joinToString("\n")

    suspend fun contact(name: String): String {
        phone.need(Access.CONTACTS)
        val found = modules.contacts.use { it.about(name) }
        val calls = modules.contacts.use { it.appCalls(name) }.groupBy({ it.person }) { it.app.label }
        if (found.isEmpty()) return "There is nobody called $name in your contacts."
        return found.take(MOST).joinToString("\n\n") { one -> (listOf(one.name) + one.lines + calls[one.name]?.distinct()?.let { "Can be called in: ${it.joinToString()}" }).filterNotNull().joinToString("\n") }
    }

    private fun told(alerts: List<Alert>, none: String): String {
        val lines = alerts.take(MOST).map { alert -> oneLine(Arrived(listOf(alert.app, alert.from).filter(String::isNotEmpty).joinToString(", "), alert.text, alert.at)) to shelf.mark("notification", alert) + if (alert.buttons.isEmpty()) "" else " (buttons: ${alert.buttons.joinToString()})" }
        return if (lines.isEmpty()) none else lines.joinToString("\n") { (line, name) -> modules.security.use { it.hideCodes(line) } + name }
    }

    /** What waits from the person or app called [from], or from all when it is empty. */
    suspend fun alerts(from: String): List<Alert> {
        phone.need(Access.NOTIFICATIONS)
        return modules.notifications.use { it.waiting() }.filter { it.from.contains(from.trim(), ignoreCase = true) || it.app.contains(from.trim(), ignoreCase = true) }
    }

    suspend fun calls(kind: CallKind): String {
        phone.need(Access.MISSED_CALLS)
        val calls = modules.calls.use { it.recent(kind, lately()) }
        return if (calls.isEmpty()) "No such calls in the last two days." else told(calls)
    }

    suspend fun agenda(days: Days): String {
        phone.need(Access.CALENDAR)
        val read = calendars()
        if (read.isEmpty()) throw Problem("The launcher finds no calendar on this phone to read. See Settings, Calendars.")
        val on = modules.calendar.use { it.on(days, without = calendarsOff()) }
        return agenda(on.take(MOST_EVENTS), days, LocalDate.now(), ::named) + if (on.isEmpty()) " I looked in: ${read.joinToString { it.name }}." else ""
    }

    suspend fun appointments(words: String, days: Days): String {
        phone.need(Access.CALENDAR)
        val found = modules.calendar.use { it.find(words, days, without = calendarsOff()) }
        return if (found.isEmpty()) "Nothing in the calendar fits “$words”." else agenda(found.take(MOST_EVENTS), days, LocalDate.now(), ::named)
    }

    suspend fun freeTimes(gap: Gap): String {
        phone.need(Access.CALENDAR)
        return freeTimes(modules.calendar.use { it.free(gap, without = calendarsOff()) }.take(MOST), LocalDate.now()) + "\nWhat lasts all day isn't counted."
    }

    /** What else is on while [one] is. */
    fun overlaps(one: Appointment): List<Appointment> = if (one.allDay) emptyList() else modules.calendar.use { it.on(Days(one.from.toLocalDate(), one.until.toLocalDate()), without = calendarsOff()) }
        .filter { !it.allDay && it.event != one.event && it.from < one.until && one.from < it.until }

    private fun named(one: Appointment) = shelf.mark("event", one)

    fun nextAlarm(): String = modules.clock.use { it.nextAlarm() }?.let { "The next alarm rings ${moment(dateTime(it))}. Android doesn't show the others, nor any timers." } ?: "No alarm is set. Android doesn't show timers."

    /** What the person had done in the last day without an AI. */
    fun commands(): String = modules.chats.use { it.commands(System.currentTimeMillis() - DateUtils.DAY_IN_MILLIS) }
        .joinToString("\n") { "${moment(dateTime(it.at))}, ${if (it.mine) "the user said" else "the launcher answered"}: ${it.text}" }.ifEmpty { "There were no quick commands in the last day." }

    private fun dateTime(at: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())

    suspend fun calendarNames(): String {
        phone.need(Access.CALENDAR)
        return calendars().joinToString("\n") { "${it.name} (${it.source})" + if (it.writable) "" else ", can only be read" }.ifEmpty { "There are no calendars." }
    }

    /** The calendars that the person didn't switch off. */
    fun calendars(): List<OwnCalendar> = calendarsOff().let { off -> modules.calendar.use { it.all() }.filter { it.id !in off } }

    private fun calendarsOff() = modules.settings.use { it.read() }.calendarsOff

    /** One line for each, with its SIM card when there are several. */
    private fun told(arrived: List<Arrived>): String {
        val sims = if (Access.SIM_CARDS in phone.granted) modules.sims.use { it.all() }.takeIf { it.size > 1 }.orEmpty() else emptyList()
        return arrived.joinToString("\n") { one -> oneLine(one) + (sims.find { it.id == one.sim }?.let { " (SIM card ${it.name})" } ?: "") }
    }

    private fun oneLine(arrived: Arrived) = "${arrived.from}, ${DateUtils.getRelativeTimeSpanString(arrived.at)}: ${arrived.text}"

    /** Without access to the contacts, a number is still a name. */
    private fun nameOf(number: String) = if (Access.CONTACTS in phone.granted) modules.contacts.use { it.nameOf(number) } else number

    /** Numbers are written with or without their country code, so only their ends are compared. */
    private fun sameNumber(one: String, other: String) = one.filter(Char::isDigit).takeLast(COMPARED).let { it.length == COMPARED && other.filter(Char::isDigit).endsWith(it) }

    private fun lately() = System.currentTimeMillis() - 2 * DateUtils.DAY_IN_MILLIS

    private companion object {
        const val MOST = 15
        const val MOST_EVENTS = 40
        const val COMPARED = 9
    }
}
