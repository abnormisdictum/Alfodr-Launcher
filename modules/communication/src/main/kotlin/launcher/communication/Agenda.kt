package launcher.communication

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.RunningTimer

/** What is [on] in [days], in words: one line each, under its day when there are several. */
fun agenda(on: List<Appointment>, days: Days, today: LocalDate, named: (Appointment) -> String = { "" }): String {
    if (on.isEmpty()) return nameOf(days.first, today) + (if (days.first == days.last) "" else " to " + nameOf(days.last, today)) + ": nothing in your calendar."
    return on.groupBy { maxOf(it.from.toLocalDate(), days.first) }.entries.joinToString("\n") { (day, some) -> nameOf(day, today) + ":\n" + some.joinToString("\n") { line(it) + named(it) } }
}

/** The [times] when nothing is on, in words. */
fun freeTimes(times: List<Pair<LocalDateTime, LocalDateTime>>, today: LocalDate): String =
    times.joinToString("\n") { (from, until) -> "${nameOf(from.toLocalDate(), today)}, ${clock(from)} to ${clock(until)}" }.ifEmpty { "There is no free time of that length then." }

private fun line(one: Appointment) = (if (one.allDay) "All day" else "${clock(one.from)} to ${clock(one.until)}") + ", ${one.title}" + (if (one.place.isEmpty()) "" else ", ${one.place}") + if (one.series) ", repeats" else ""

/** When [one] is, in full, for the person to check. */
internal fun whenIs(one: Appointment, today: LocalDate = LocalDate.now()): String = "${nameOf(one.from.toLocalDate(), today)}, " + if (one.allDay) "all day" else "${clock(one.from)} to ${clock(one.until)}"

/** One moment, such as "Tomorrow, Friday 25 December, 07:30". */
fun moment(at: LocalDateTime, today: LocalDate = LocalDate.now()): String = "${nameOf(at.toLocalDate(), today)}, ${clock(at)}"

/** What the [timers] and the next [alarm] are at [now], in words. */
fun timersAndAlarm(timers: List<RunningTimer>, alarm: LocalDateTime?, now: Long): String {
    val running = timers.joinToString(" ") { timer ->
        val name = "Your ${nameOf(timer)}"
        val left = ((timer.ends - now) / 1000).toInt()
        if (left > 0) "$name has ${length(left)} left." else "$name is over."
    }.ifEmpty { "There is no timer." }
    return running + if (alarm == null) " No alarm is set." else " The next alarm rings ${moment(alarm)}."
}

/** "pasta timer for 9 minutes". */
fun nameOf(timer: RunningTimer): String = "${timer.label.lowercase()} timer for ${length(timer.seconds)}".trim()

/** "Tomorrow, Friday 25 December". */
private fun nameOf(day: LocalDate, today: LocalDate): String {
    val near = when (day) { today -> "Today, "; today.plusDays(1) -> "Tomorrow, "; else -> "" }
    return near + day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy"))
}

private fun clock(time: LocalDateTime) = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
