package launcher.catalogue

import java.net.URLEncoder
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.AppKind
import launcher.contracts.ContactForm
import launcher.contracts.Link
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.Way

/** The link that makes another app do [action], or null when no link does. */
internal fun linkFor(action: Action, apps: List<App>): Link? = when (action) {
    is Action.Timer -> Link("android.intent.action.SET_TIMER", extras = mapOf(ALARM + "LENGTH" to action.seconds, ALARM + "MESSAGE" to action.label, ALARM + "SKIP_UI" to true))
    is Action.Alarm -> Link("android.intent.action.SET_ALARM", extras = mapOf(ALARM + "HOUR" to action.hour, ALARM + "MINUTES" to action.minute, ALARM + "MESSAGE" to action.label, ALARM + "SKIP_UI" to true) + if (action.days.isEmpty()) emptyMap() else mapOf(ALARM + "DAYS" to action.days.map(::androidDay)))
    is Action.DismissAlarm -> Link("android.intent.action.DISMISS_ALARM", extras = searched(action))
    is Action.SnoozeAlarm -> Link("android.intent.action.SNOOZE_ALARM", extras = action.minutes?.let { mapOf(ALARM + "SNOOZE_DURATION" to it) }.orEmpty())
    is Action.StopTimer -> Link("android.intent.action.DISMISS_TIMER")
    is Action.ShowClock -> Link("android.intent.action.SHOW_" + if (action.timers) "TIMERS" else "ALARMS")
    is Action.Navigate -> route(action, apps)
    is Action.ShowPlace -> Link(VIEW, "geo:0,0?q=" + encoded(action.place))
    is Action.ShareText -> Link(SEND, app = action.app?.id.orEmpty(), extras = mapOf(TEXT to action.text), type = "text/plain")
    is Action.OpenPage -> Link(VIEW, action.address)
    is Action.OpenCamera -> Link("android.media.action." + if (action.video) "VIDEO_CAMERA" else "STILL_IMAGE_CAMERA")
    is Action.Play -> Link(PLAY, app = action.app?.id.orEmpty(), extras = mapOf("query" to action.what, "android.intent.extra.focus" to "vnd.android.cursor.item/*"))
    is Action.SearchWeb -> Link("android.intent.action.WEB_SEARCH", extras = mapOf("query" to action.words))
    is Action.WriteInApp -> message(action)
    is Action.CallInApp -> action.way?.let { Link(VIEW, "content://com.android.contacts/data/${it.row}", it.app.id, type = it.type) }
    is Action.WriteGroup -> Link(SEND_TO, "smsto:" + action.to.joinToString(";") { it.number }, extras = mapOf("sms_body" to action.text))
    is Action.SendFile -> action.file?.let { Link(SEND, app = action.app.id, extras = mapOf(TEXT to action.text), type = it.type, file = it.address) }
    is Action.WriteEmail -> email(action)
    is Action.AddContact -> if (action.into.isEmpty()) Link("android.intent.action.INSERT", "content://com.android.contacts/contacts", extras = filled(action.form)) else intoContact(action.form)
    is Action.ChangeContact -> intoContact(action.form)
    else -> null
}

/** Google Maps can start the route at once; any other maps app shows the place. */
private fun route(action: Action.Navigate, apps: List<App>): Link {
    val app = action.app?.id ?: GOOGLE_MAPS.takeIf { apps.any { it.id == GOOGLE_MAPS } }
    if (app != GOOGLE_MAPS) return Link(VIEW, "geo:0,0?q=" + encoded(action.place), app.orEmpty())
    val way = when (action.way) { Way.DRIVE -> ""; Way.WALK -> "&mode=w"; Way.CYCLE -> "&mode=b" }
    return Link(VIEW, "google.navigation:q=" + encoded(action.place) + way, GOOGLE_MAPS)
}

/** How the clock app finds the alarm that is meant. */
private fun searched(action: Action.DismissAlarm): Map<String, Any> {
    val time = action.time
    return when {
        time != null -> mapOf(SEARCHED to "android.time", ALARM + "HOUR" to time.hour, ALARM + "MINUTES" to time.minute)
        action.label.isNotEmpty() -> mapOf(SEARCHED to "android.label", ALARM + "MESSAGE" to action.label)
        else -> mapOf(SEARCHED to "android.next")
    }
}

/** Android's week begins on Sunday, which is 1. */
private fun androidDay(day: Int) = day % 7 + 1

private fun message(action: Action.WriteInApp): Link {
    val app = requireNotNull(action.app)
    if (!action.to.number.startsWith("+")) throw Problem("${app.label} needs ${action.to.name}'s number with its country code, such as +44. Add it in your contacts.")
    val number = action.to.number.filter(Char::isDigit)
    return when (app) {
        Messenger.WHATSAPP, Messenger.WHATSAPP_BUSINESS -> Link(VIEW, "https://wa.me/$number?text=" + encoded(action.text), app.app)
        // Signal takes the person or the words, never both: the words are on the clipboard then.
        Messenger.SIGNAL -> Link(VIEW, "sgnl://signal.me/#p/+$number", app.app)
        Messenger.TELEGRAM -> Link(VIEW, "tg://resolve?phone=$number&text=" + encoded(action.text), app.app)
    }
}

/** The addresses are in the link too: some apps read only that, and others only the extras. */
private fun email(action: Action.WriteEmail): Link {
    fun all(people: List<Person>) = people.map(Person::number)
    val extras = mapOf(EXTRA + "EMAIL" to all(action.to), EXTRA + "CC" to all(action.cc), EXTRA + "BCC" to all(action.bcc), EXTRA + "SUBJECT" to action.subject, TEXT to action.text).filterValues { it != emptyList<String>() }
    val file = action.file
    if (file != null) return Link(SEND, app = action.app?.id.orEmpty(), extras = extras, type = file.type, file = file.address)
    val more = listOf("cc" to all(action.cc).joinToString(","), "bcc" to all(action.bcc).joinToString(","), "subject" to action.subject, "body" to action.text).filter { it.second.isNotEmpty() }
    return Link(SEND_TO, "mailto:" + all(action.to).joinToString(",") { encoded(it) } + more.joinToString("&", "?") { (name, value) -> name + "=" + encoded(value) }, action.app?.id.orEmpty(), extras)
}

/** Every contacts app lets the person pick the contact here, and then fills in what is new. Opening one contact directly fills in nothing in some, such as Fossify's. */
private fun intoContact(form: ContactForm) = Link("android.intent.action.INSERT_OR_EDIT", extras = filled(form) - "name", type = "vnd.android.cursor.item/contact")

private fun filled(form: ContactForm) = mapOf("name" to form.name, "phone" to form.number, "email" to form.email).filterValues(String::isNotEmpty)

/** The link that every app for [kind] opens, to find out which there are. */
internal fun sampleOf(kind: AppKind): Link = when (kind) {
    AppKind.MAIL -> Link(SEND_TO, "mailto:")
    AppKind.CLOCK -> Link("android.intent.action.SET_ALARM")
    AppKind.MAPS -> Link(VIEW, "geo:0,0")
    AppKind.MUSIC -> Link(PLAY)
    AppKind.BROWSER -> Link(VIEW, "https://example.com")
    AppKind.NOTES -> Link(SEND, type = "text/plain")
}

private fun encoded(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

private const val VIEW = "android.intent.action.VIEW"
private const val SEND = "android.intent.action.SEND"
private const val SEND_TO = "android.intent.action.SENDTO"
private const val PLAY = "android.media.action.MEDIA_PLAY_FROM_SEARCH"
private const val EXTRA = "android.intent.extra."
private const val TEXT = EXTRA + "TEXT"
private const val ALARM = "android.intent.extra.alarm."
private const val SEARCHED = "android.intent.extra.alarm.SEARCH_MODE"
private const val GOOGLE_MAPS = "com.google.android.apps.maps"
