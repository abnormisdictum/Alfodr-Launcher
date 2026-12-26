package launcher.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.Edit
import launcher.contracts.Gap
import launcher.contracts.Going
import launcher.contracts.OwnCalendar
import launcher.contracts.Problem
import launcher.contracts.Which

/** Reads the calendars on the phone, and changes what is in them, one appointment or series at a time. */
class PhoneCalendar(private val context: Context) {

    /** Every calendar that apps put into Android's shared store, those of one account together. */
    fun all(): List<OwnCalendar> = allowed { read(Calendars.CONTENT_URI, ABOUT, null, "${Calendars.ACCOUNT_TYPE}, ${Calendars.ACCOUNT_NAME}, ${Calendars._ID}", ::calendar) }

    /** What is on in [days], in all calendars but those in [without], the earliest first. What the person declined is left out. */
    fun on(days: Days, without: Set<Long>): List<Appointment> = inDays(Instances.CONTENT_URI, "", days, without)

    /** Those among [on] with all of [words] in the title, the place, the notes or the guests. */
    fun find(words: String, days: Days, without: Set<Long>): List<Appointment> = inDays(Instances.CONTENT_SEARCH_URI, words, days, without)

    /** [one] as it is now, or null when it was changed or deleted since it was read. */
    fun again(one: Appointment): Appointment? = on(Days(one.from.toLocalDate()), emptySet()).find { it == one }

    /** The times when the person has nothing on. */
    fun free(gap: Gap, without: Set<Long>): List<Pair<LocalDateTime, LocalDateTime>> = freeTimes(gap, on(gap.days, without), LocalDateTime.now())

    fun edited(old: Appointment, edit: Edit): Appointment = changed(old, edit)

    /** How many others are invited to [one]. */
    fun guests(one: Appointment): Int = allowed { read(Attendees.CONTENT_URI, arrayOf(Attendees._ID), "${Attendees.EVENT_ID} = ${one.event} AND ${Attendees.ATTENDEE_RELATIONSHIP} != ${Attendees.RELATIONSHIP_ORGANIZER}", null) { it.getLong(0) }.size }

    private fun inDays(where: Uri, words: String, days: Days, without: Set<Long>): List<Appointment> = allowed {
        // Days without a time are kept in UTC, so the search reaches a day further on both sides.
        val address = where.buildUpon().also { ContentUris.appendId(it, millis(days.first.minusDays(1).atStartOfDay())); ContentUris.appendId(it, millis(days.last.plusDays(2).atStartOfDay())); if (words.isNotEmpty()) it.appendPath(words) }.build()
        // Calendars that another app marked as hidden count too: here, the person chooses in the launcher's own settings.
        read(address, COLUMNS, "${Instances.SELF_ATTENDEE_STATUS} != ${Attendees.ATTENDEE_STATUS_DECLINED}", Instances.BEGIN, ::appointment)
            .filter { it.calendar !in without }
            .filter { it.from < days.last.plusDays(1).atStartOfDay() && (it.until > days.first.atStartOfDay() || it.from >= days.first.atStartOfDay()) }.sortedBy { it.from }
    }

    /** Puts [what] into [calendar]. Nobody is invited. */
    fun add(what: Appointment, calendar: OwnCalendar): Unit = allowed {
        val added = context.contentResolver.insert(Events.CONTENT_URI, values(what, calendar)) ?: throw Problem("The calendar didn't take it.")
        val reminder = ContentValues().apply { put(Reminders.EVENT_ID, ContentUris.parseId(added)); put(Reminders.MINUTES, what.remind ?: Reminders.MINUTES_DEFAULT); put(Reminders.METHOD, if (what.remind == null) Reminders.METHOD_DEFAULT else Reminders.METHOD_ALERT) }
        context.contentResolver.insert(Reminders.CONTENT_URI, reminder)
    }

    /** Makes [old] into [new]. */
    fun change(old: Appointment, new: Appointment, which: Which): Unit = allowed {
        checkDay(old, new, which)
        when {
            !old.series -> update(old, times(new, new.from) + words(new))
            which == Which.THIS -> except(old, times(new, new.from, rule = "") + words(new))
            which == Which.ALL -> update(old, (if (old.from == new.from && old.until == new.until) ContentValues() else times(new, begun(old).toLocalDate().atTime(new.from.toLocalTime()), rule(old))) + words(new))
            // Android itself ends the old series and begins the new one, but takes over a number of times uncounted.
            "COUNT=" in rule(old) -> throw Problem("This series ends after a number of times. Change only this one, or all of them.")
            else -> except(old, times(new, new.from, rule(old)) + words(new))
        }
    }

    fun delete(one: Appointment, which: Which): Unit = allowed {
        when {
            one.series && which == Which.THIS -> except(one, ContentValues().apply { put(Events.STATUS, Events.STATUS_CANCELED) })
            one.series && which == Which.LATER && begun(one) < one.from -> update(one, ContentValues().apply { put(Events.RRULE, ending(rule(one), justBefore(one))) })
            else -> if (context.contentResolver.delete(address(one), null, null) == 0) throw Problem("The calendar didn't delete it.")
        }
    }

    /** Tells the one who invited the person whether they are [going]. */
    fun answer(one: Appointment, going: Going): Unit = allowed {
        val values = ContentValues().apply { put(Attendees.ATTENDEE_STATUS, ANSWERS.getValue(going)) }
        val told = context.contentResolver.update(Attendees.CONTENT_URI, values, "${Attendees.EVENT_ID} = ? AND lower(${Attendees.ATTENDEE_EMAIL}) = lower(?)", arrayOf("${one.event}", ownerOf(one.calendar)))
        if (told == 0) throw Problem("“${one.title}” isn't an invitation to you in this calendar.")
    }

    private fun address(one: Appointment) = ContentUris.withAppendedId(Events.CONTENT_URI, one.event)

    private fun update(one: Appointment, values: ContentValues) { if (context.contentResolver.update(address(one), values, null, null) == 0) throw Problem("The calendar didn't take the change.") }

    /** Makes this one of a series differ from the others. */
    private fun except(one: Appointment, values: ContentValues) {
        values.put(Events.ORIGINAL_INSTANCE_TIME, millis(one.from, zoneOf(one.allDay)))
        context.contentResolver.insert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, one.event), values)?.takeIf { ContentUris.parseId(it) > 0 } ?: throw Problem("The calendar didn't take the change.")
    }

    /** When the series of [one] began. */
    private fun begun(one: Appointment): LocalDateTime = read(address(one), arrayOf(Events.DTSTART), null, null) { time(it.getLong(0), one.allDay) }.first()

    private fun rule(one: Appointment): String = read(address(one), arrayOf(Events.RRULE), null, null) { it.getString(0).orEmpty() }.first()

    private fun ownerOf(calendar: Long): String = read(Calendars.CONTENT_URI, arrayOf(Calendars.OWNER_ACCOUNT), "${Calendars._ID} = $calendar", null) { it.getString(0).orEmpty() }.firstOrNull().orEmpty()

    /** The last moment before [one], as rules write it. */
    private fun justBefore(one: Appointment) = if (one.allDay) one.from.minusDays(1).format(DateTimeFormatter.ofPattern("yyyyMMdd"))
    else one.from.minusSeconds(1).atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))

    private fun values(what: Appointment, calendar: OwnCalendar) = (times(what, what.from, ruleFor(what.repeat)) + words(what)).apply { put(Events.CALENDAR_ID, calendar.id) }

    private fun words(what: Appointment) = ContentValues().apply {
        put(Events.TITLE, what.title)
        put(Events.EVENT_LOCATION, what.place)
        put(Events.DESCRIPTION, what.notes)
    }

    /** What begins at [from] and lasts as long as [what]. Android wants the length for a series or one of it, where [rule] isn't null, and the end for anything else. */
    private fun times(what: Appointment, from: LocalDateTime, rule: String? = null) = ContentValues().apply {
        val zone = zoneOf(what.allDay)
        val length = Duration.between(what.from, what.until)
        put(Events.DTSTART, millis(from, zone))
        if (rule == null) put(Events.DTEND, millis(from.plus(length), zone))
        else put(Events.DURATION, if (what.allDay) "P${length.toDays()}D" else "P${length.seconds}S")
        if (!rule.isNullOrEmpty()) put(Events.RRULE, rule)
        put(Events.ALL_DAY, if (what.allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (what.allDay) "UTC" else zone.id)
    }

    private operator fun ContentValues.plus(more: ContentValues) = apply { putAll(more) }

    private fun appointment(row: Cursor): Appointment {
        val allDay = row.getInt(3) == 1
        return Appointment(row.getString(0)?.ifBlank { null } ?: "Busy", time(row.getLong(1), allDay), time(row.getLong(2), allDay), allDay, row.getString(4).orEmpty(),
            row.getString(7).orEmpty(), event = row.getLong(6), calendar = row.getLong(5), series = !row.getString(8).isNullOrEmpty())
    }

    private fun calendar(row: Cursor) = OwnCalendar(row.getLong(0), row.getString(1).orEmpty(), row.getString(2).orEmpty(), synced = row.getInt(3) == 1, writable = row.getInt(4) >= Calendars.CAL_ACCESS_CONTRIBUTOR, source = sourceOf(row.getString(5).orEmpty()))

    /** The name people know for a kind of account. */
    private fun sourceOf(kind: String) = SOURCES.entries.find { kind.startsWith(it.key) }?.value ?: kind

    private fun <T> read(address: Uri, columns: Array<String>, which: String?, order: String?, row: (Cursor) -> T): List<T> {
        val cursor = context.contentResolver.query(address, columns, which, null, order) ?: throw Problem("Android's calendar store isn't answering.")
        return cursor.use { generateSequence { if (it.moveToNext()) row(it) else null }.toList() }
    }

    private fun time(millis: Long, allDay: Boolean) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zoneOf(allDay))

    private fun millis(time: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()) = time.atZone(zone).toInstant().toEpochMilli()

    /** Android keeps whole days in UTC, wherever the phone is. */
    private fun zoneOf(allDay: Boolean): ZoneId = if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()

    private fun <T> allowed(block: () -> T): T = try {
        block()
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not use your calendar yet. Allow it in Settings, Phone access.", cause = refused)
    }

    private companion object {
        val COLUMNS = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION, Instances.CALENDAR_ID, Instances.EVENT_ID, Instances.DESCRIPTION, Instances.RRULE)
        val ANSWERS = mapOf(Going.YES to Attendees.ATTENDEE_STATUS_ACCEPTED, Going.NO to Attendees.ATTENDEE_STATUS_DECLINED, Going.MAYBE to Attendees.ATTENDEE_STATUS_TENTATIVE)
        val ABOUT = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.SYNC_EVENTS, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.ACCOUNT_TYPE)
        val SOURCES = mapOf("bitfire.at.davdroid" to "DAVx⁵", "com.google" to "Google", CalendarContract.ACCOUNT_TYPE_LOCAL to "Only on this phone")
    }
}
