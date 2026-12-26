package launcher.catalogue

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.Domain
import launcher.contracts.Edit
import launcher.contracts.Gap
import launcher.contracts.Going
import launcher.contracts.Problem
import launcher.contracts.Repeat
import launcher.contracts.Tool
import launcher.contracts.Which

/** The tools for the calendar and the clock. */

private val EVENT = mapOf("title" to "What it is", "day" to "Such as tomorrow, friday, 3 march or 2026-12-27", "time" to "When it starts, such as 3:30 pm. Leave it out for a whole day", "length" to "How long, such as 30 minutes. An hour if the user didn't say")

private const val ID = "Its id, such as event 3"
private const val SERIES = "For one of a series, when the user said it: this, later or all"
private val EVENT_CHANGES = mapOf("title" to "The new title", "day" to "The new day", "time" to "The new time when it starts", "length" to "How long it is now", "place" to "The new place", "notes" to "The new notes")

internal val CALENDAR_TOOLS = listOf(
    Offer(Tool("read_calendar", "See what is in the user's calendar.", mapOf("days" to "Such as today, tomorrow, friday, this week, next week or 2026-12-27")), Domain.CALENDAR, basic = true) { Action.ReadCalendar(someDays()) },
    Offer(Tool("add_event", "Put an appointment into the user's calendar. The user is asked first.", EVENT + mapOf("place" to "Where it is", "notes" to "Anything else to keep with it", "reminder" to "How many minutes before to remind", "repeat" to listed<Repeat>(), "calendar" to "The calendar, only when the user names one"), setOf("time", "length", "place", "notes", "reminder", "repeat", "calendar")), Domain.CALENDAR) { Action.AddAppointment(appointment(), maybe("calendar")) },
    Offer(Tool("find_event", "Search the calendar by words, a person or a place. It gives each event an id.", mapOf("words" to "What to look for", "days" to "Such as next week or friday. Leave it out for the last month and the year to come"), setOf("days")), Domain.CALENDAR) { Action.FindAppointment(need("words"), daysOr(Days(today.minusDays(30), today.plusYears(1)))) },
    Offer(Tool("find_free_time", "Find when the user has nothing on.", mapOf("length" to "How long it must be, such as 1 hour", "days" to "Such as tomorrow or next week", "from" to "The earliest time of day, 9:00 if you leave it out", "until" to "The latest, 18:00 if you leave it out"), setOf("from", "until")), Domain.CALENDAR) { Action.FindFreeTime(Gap(someDays(), length(), timeOr("from", LocalTime.of(9, 0)), timeOr("until", LocalTime.of(18, 0)))) },
    Offer(Tool("change_event", "Change an event that read_calendar or find_event showed. Give only what changes. The user is asked first.", mapOf("id" to ID) + EVENT_CHANGES + ("which" to SERIES), EVENT_CHANGES.keys + "which"), Domain.CALENDAR, needs = Access.CHANGE_CALENDAR) { Action.ChangeAppointment(need("id"), edit(), which()) },
    Offer(Tool("delete_event", "Delete an event that read_calendar or find_event showed. The user is asked first.", mapOf("id" to ID, "which" to SERIES), setOf("which")), Domain.CALENDAR, needs = Access.CHANGE_CALENDAR) { Action.DeleteAppointment(need("id"), which()) },
    Offer(Tool("answer_invitation", "Answer an invitation that is in the calendar. The user is asked first.", mapOf("id" to ID, "answer" to listed<Going>())), Domain.CALENDAR, needs = Access.CHANGE_CALENDAR) { Action.AnswerInvitation(need("id"), oneOf("answer")) },
    Offer(Tool("list_calendars", "List the calendars on the phone, and which can be written to."), Domain.CALENDAR) { Action.ListCalendars },
    Offer(Tool("add_to_calendar", "Put an appointment into the user's calendar. The user is asked first.", EVENT + ("title" to "What it is, with the place if the user said one"), setOf("time", "length")), null, basic = true) { Action.AddAppointment(appointment()) },
)

internal val CLOCK_TOOLS = listOf(
    Offer(Tool("next_alarm", "See when the next alarm rings. The other alarms and all timers can't be seen."), Domain.CLOCK) { Action.NextAlarm },
    Offer(Tool("recent_commands", "See what the user set or did in the last day by a quick command, such as a timer or an alarm, which you weren't told about. Look here when they ask about something that they just set."), Domain.CLOCK) { Action.RecentCommands },
    Offer(Tool("dismiss_alarm", "Have the clock app switch an alarm off, the next one if you give neither time nor label. The user is asked first.", mapOf("time" to "When it rings", "label" to "Its name"), setOf("time", "label")), Domain.CLOCK) { Action.DismissAlarm(if (maybe("time").isEmpty()) null else time(), maybe("label")) },
    Offer(Tool("snooze_alarm", "Have the clock app ring the alarm that rings now again later. The user is asked first.", mapOf("minutes" to "How many minutes later"), setOf("minutes")), Domain.CLOCK) { Action.SnoozeAlarm(if (maybe("minutes").isEmpty()) null else number("minutes", 1..60)) },
    Offer(Tool("stop_timer", "Stop the timers that have run out. One that still runs can only be stopped in the clock app."), Domain.CLOCK) { Action.StopTimer },
    Offer(Tool("show_alarms", "Open the list of alarms in the clock app."), Domain.CLOCK) { Action.ShowClock(timers = false) },
    Offer(Tool("show_timers", "Open the timers in the clock app."), Domain.CLOCK) { Action.ShowClock(timers = true) },
    Offer(Tool("set_timer", "Start a timer, also as a reminder after some time.", mapOf("length" to "How long, as the user said it, such as 90 seconds or 12 minutes", "label" to "What it is for"), setOf("label")), Domain.CLOCK, basic = true) { Action.Timer(length(), maybe("label")) },
    Offer(Tool("set_alarm", "Set an alarm for the next time it is this time of day, or for certain days of every week.", mapOf("time" to "The time as the user said it, such as 7:30 pm or a quarter to seven", "days" to "Such as monday, friday or weekdays, only when it should ring every week", "label" to "What it is for"), setOf("days", "label")), Domain.CLOCK) { time().let { Action.Alarm(it.hour, it.minute, maybe("label"), weekdays(maybe("days"))) } },
    Offer(Tool("set_alarm", "Set an alarm for the next time it is this time of day.", mapOf("time" to "The time as the user said it, such as 7:30 pm or a quarter to seven", "label" to "What it is for"), setOf("label")), null, basic = true) { time().let { Action.Alarm(it.hour, it.minute, maybe("label")) } },
)

private fun Wish.appointment(): Appointment {
    val day = oneDay()
    val wholeDay = maybe("time").isEmpty()
    val from = if (wholeDay) day.atStartOfDay() else day.atTime(time())
    val until = if (wholeDay) from.plusDays(1) else from.plusSeconds((if (maybe("length").isEmpty()) 3600 else length()).toLong())
    return Appointment(need("title"), from, until, allDay = wholeDay, place = maybe("place"), notes = maybe("notes"), remind = if (maybe("reminder").isEmpty()) null else number("reminder", 0..40_320), repeat = oneOf("repeat", Repeat.NEVER))
}

private fun Wish.edit(): Edit {
    fun <T> given(name: String, read: () -> T): T? = if (maybe(name).isEmpty()) null else read()
    val edit = Edit(given("title") { need("title") }, given("day", ::oneDay), given("time", ::time), given("length", ::length), given("place") { need("place") }, given("notes") { need("notes") })
    return if (edit == Edit()) throw Problem("Say what to change.") else edit
}

private fun Wish.which(): Which? = if (maybe("which").isEmpty()) null else oneOf<Which>("which")

private fun Wish.oneDay(): LocalDate = day(need("day"), today) ?: throw Problem("day must look like tomorrow, friday or 2026-12-27.")

private fun Wish.someDays(): Days = days(need("days"), today) ?: throw Problem("days must look like tomorrow, this week or 2026-12-27.")

private fun Wish.daysOr(usual: Days): Days = if (maybe("days").isEmpty()) usual else someDays()

private fun Wish.timeOr(name: String, usual: LocalTime): LocalTime = if (maybe(name).isEmpty()) usual else time(name)

/** "monday, friday" as 1 and 5; nothing for an alarm that rings once. */
internal fun weekdays(said: String): List<Int> = when (val text = plain(said)) {
    "" -> emptyList()
    "weekdays", "every weekday" -> (1..5).toList()
    "weekends", "the weekend" -> listOf(6, 7)
    "every day", "daily" -> (1..7).toList()
    else -> text.split(' ').filter { it != "and" && it != "every" }.map { word -> DayOfWeek.entries.find { it.name.lowercase() == word.removeSuffix("s") }?.value ?: throw Problem("days must look like monday, friday or weekdays.") }.distinct()
}
