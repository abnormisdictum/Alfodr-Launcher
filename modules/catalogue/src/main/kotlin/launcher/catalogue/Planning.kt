package launcher.catalogue

import java.time.DayOfWeek
import launcher.contracts.Action
import launcher.contracts.Appointment
import launcher.contracts.Domain
import launcher.contracts.Problem
import launcher.contracts.Tool

/** The tools for the calendar and the clock. */

private val EVENT = mapOf("title" to "What it is", "day" to "Such as tomorrow, friday, 3 march or 2026-12-27", "time" to "When it starts, such as 3:30 pm. Leave it out for a whole day", "length" to "How long, such as 30 minutes. An hour if the user didn't say")

internal val CALENDAR_TOOLS = listOf(
    Offer(Tool("read_calendar", "See what is in the user's calendar.", mapOf("days" to "Such as today, tomorrow, friday, this week, next week or 2026-12-27")), Domain.CALENDAR, basic = true) { Action.ReadCalendar(days(need("days"), today) ?: throw Problem("days must look like tomorrow, this week or 2026-12-27.")) },
    Offer(Tool("add_event", "Put an appointment into the user's calendar. The user is asked first.", EVENT + mapOf("place" to "Where it is", "calendar" to "The calendar, only when the user names one"), setOf("time", "length", "place", "calendar")), Domain.CALENDAR) { Action.AddAppointment(appointment(), maybe("calendar")) },
    Offer(Tool("list_calendars", "List the calendars on the phone, and which can be written to."), Domain.CALENDAR) { Action.ListCalendars },
    Offer(Tool("add_to_calendar", "Put an appointment into the user's calendar. The user is asked first.", EVENT + ("title" to "What it is, with the place if the user said one"), setOf("time", "length")), null, basic = true) { Action.AddAppointment(appointment()) },
)

internal val CLOCK_TOOLS = listOf(
    Offer(Tool("set_timer", "Start a timer.", mapOf("length" to "How long, as the user said it, such as 90 seconds or 12 minutes", "label" to "What it is for"), setOf("label")), Domain.CLOCK, basic = true) { Action.Timer(length(), maybe("label")) },
    Offer(Tool("set_alarm", "Set an alarm for the next time it is this time of day, or for certain days of every week.", mapOf("time" to "The time as the user said it, such as 7:30 pm or a quarter to seven", "days" to "Such as monday, friday or weekdays, only when it should ring every week", "label" to "What it is for"), setOf("days", "label")), Domain.CLOCK) { time().let { Action.Alarm(it.hour, it.minute, maybe("label"), weekdays(maybe("days"))) } },
    Offer(Tool("set_alarm", "Set an alarm for the next time it is this time of day.", mapOf("time" to "The time as the user said it, such as 7:30 pm or a quarter to seven", "label" to "What it is for"), setOf("label")), null, basic = true) { time().let { Action.Alarm(it.hour, it.minute, maybe("label")) } },
)

private fun Wish.appointment(): Appointment {
    val day = day(need("day"), today) ?: throw Problem("day must look like tomorrow, friday or 2026-12-27.")
    val wholeDay = maybe("time").isEmpty()
    val from = if (wholeDay) day.atStartOfDay() else day.atTime(time())
    val until = if (wholeDay) from.plusDays(1) else from.plusSeconds((if (maybe("length").isEmpty()) 3600 else length()).toLong())
    return Appointment(need("title"), from, until, allDay = wholeDay, place = maybe("place"))
}

/** "monday, friday" as 1 and 5; nothing for an alarm that rings once. */
internal fun weekdays(said: String): List<Int> = when (val text = plain(said)) {
    "" -> emptyList()
    "weekdays", "every weekday" -> (1..5).toList()
    "weekends", "the weekend" -> listOf(6, 7)
    "every day", "daily" -> (1..7).toList()
    else -> text.split(' ').filter { it != "and" && it != "every" }.map { word -> DayOfWeek.entries.find { it.name.lowercase() == word.removeSuffix("s") }?.value ?: throw Problem("days must look like monday, friday or weekdays.") }.distinct()
}
