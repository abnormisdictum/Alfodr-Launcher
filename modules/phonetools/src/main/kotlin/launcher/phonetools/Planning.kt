package launcher.phonetools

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

private val EVENT = mapOf("title" to "", "day" to "such as tomorrow, friday or 2026-12-27", "time" to "start, such as 3:30 pm; none for a whole day", "length" to "such as 30 minutes, else an hour")

private const val ID = "its id, such as event 3"
private const val SERIES = "of a series, only if said: this, later or all"
private val EVENT_CHANGES = mapOf("title" to "", "day" to "", "time" to "start", "length" to "", "place" to "", "notes" to "")

internal val CALENDAR_TOOLS = listOf(
    Offer(Tool("read_calendar", "Read the calendar.", mapOf("days" to "such as today, friday, next week or 2026-12-27")), Domain.CALENDAR, basic = true, needs = Access.CALENDAR) { Action.ReadCalendar(someDays()) },
    Offer(Tool("add_event", "Add an event.", EVENT + mapOf("place" to "", "notes" to "", "reminder" to "minutes before", "repeat" to listed<Repeat>(), "calendar" to "only if named"), setOf("time", "length", "place", "notes", "reminder", "repeat", "calendar")), Domain.CALENDAR, needs = Access.CHANGE_CALENDAR) { Action.AddAppointment(appointment(), maybe("calendar")) },
    Offer(Tool("find_event", "Search the calendar by words, person or place, and get ids.", mapOf("words" to "", "days" to "such as next week, else last month to next year"), setOf("days")), Domain.CALENDAR, needs = Access.CALENDAR) { Action.FindAppointment(need("words"), daysOr(Days(today.minusDays(30), today.plusYears(1)))) },
    Offer(Tool("find_free_time", "Find when the user is free.", mapOf("length" to "such as 1 hour", "days" to "such as tomorrow or next week", "from" to "time of day, else 9:00", "until" to "else 18:00"), setOf("from", "until")), Domain.CALENDAR, needs = Access.CALENDAR) { Action.FindFreeTime(Gap(someDays(), length(), timeOr("from", LocalTime.of(9, 0)), timeOr("until", LocalTime.of(18, 0)))) },
    Offer(Tool("change_event", "Change an event. Give its id and only what changes.", mapOf("id" to ID) + EVENT_CHANGES + ("which" to SERIES), EVENT_CHANGES.keys + "which"), Domain.CALENDAR, needs = Access.CHANGE_CALENDAR) { Action.ChangeAppointment(need("id"), edit(), which()) },
    Offer(Tool("delete_event", "Delete an event.", mapOf("id" to ID, "which" to SERIES), setOf("which")), Domain.CALENDAR, needs = Access.CHANGE_CALENDAR) { Action.DeleteAppointment(need("id"), which()) },
    Offer(Tool("answer_invitation", "Answer an invitation in the calendar.", mapOf("id" to ID, "answer" to listed<Going>())), Domain.CALENDAR, needs = Access.CHANGE_CALENDAR) { Action.AnswerInvitation(need("id"), oneOf("answer")) },
    Offer(Tool("list_calendars", "List the calendars, and which can be written to."), Domain.CALENDAR, needs = Access.CALENDAR) { Action.ListCalendars },
    Offer(Tool("add_to_calendar", "Add an event to the calendar.", EVENT + ("title" to "with the place if said"), setOf("time", "length")), Domain.CALENDAR, basic = true, listed = false, needs = Access.CHANGE_CALENDAR) { Action.AddAppointment(appointment()) },
)

internal val CLOCK_TOOLS = listOf(
    Offer(Tool("set_timer", "Start a timer, or a reminder after some time.", mapOf("length" to "such as 90 seconds or 12 minutes", "label" to "what for"), setOf("label")), Domain.CLOCK, basic = true) { Action.Timer(length(), maybe("label")) },
    Offer(Tool("set_alarm", "Set an alarm for the next time it is that time, or for days of every week.", mapOf("time" to "such as 7:30 pm or a quarter to seven", "days" to "only if weekly: monday, friday or weekdays", "label" to "what for"), setOf("days", "label")), Domain.CLOCK) { time().let { Action.Alarm(it.hour, it.minute, maybe("label"), weekdays(maybe("days"))) } },
    Offer(Tool("see_timers", "See the timers that are set, with the time left, and the next alarm."), Domain.CLOCK) { Action.SeeTimers },
    Offer(Tool("dismiss_alarm", "Switch an alarm off, else the next one.", mapOf("time" to "", "label" to ""), setOf("time", "label")), Domain.CLOCK) { Action.DismissAlarm(if (maybe("time").isEmpty()) null else time(), maybe("label")) },
    Offer(Tool("snooze_alarm", "Snooze the ringing alarm.", mapOf("minutes" to ""), setOf("minutes")), Domain.CLOCK) { Action.SnoozeAlarm(if (maybe("minutes").isEmpty()) null else number("minutes", 1..60)) },
    Offer(Tool("stop_timer", "Stop a timer that runs or rings.", mapOf("timer" to "its name or length, only if said, or all"), setOf("timer")), Domain.CLOCK) { stopTimer(maybe("timer")) },
    Offer(Tool("open_clock", "Show the alarms in the clock app, only when the user wants to see them."), Domain.CLOCK) { Action.ShowAlarms },
    Offer(Tool("set_alarm", "Set an alarm for the next time it is that time.", mapOf("time" to "such as 7:30 pm or a quarter to seven", "label" to "what for"), setOf("label")), Domain.CLOCK, basic = true, listed = false) { time().let { Action.Alarm(it.hour, it.minute, maybe("label")) } },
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
