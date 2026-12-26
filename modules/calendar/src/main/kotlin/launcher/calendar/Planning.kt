package launcher.calendar

import java.time.Duration
import java.time.LocalDateTime
import launcher.contracts.Appointment
import launcher.contracts.Edit
import launcher.contracts.Gap
import launcher.contracts.Problem
import launcher.contracts.Repeat
import launcher.contracts.Which

/** [old] with what [edit] changes. It stays as long as it was, unless the edit says how long. */
internal fun changed(old: Appointment, edit: Edit): Appointment {
    val allDay = old.allDay && edit.time == null
    val day = edit.day ?: old.from.toLocalDate()
    val from = if (allDay) day.atStartOfDay() else day.atTime(edit.time ?: old.from.toLocalTime())
    val until = when {
        edit.length != null && !allDay -> from.plusSeconds(edit.length!!.toLong())
        old.allDay && !allDay -> from.plusHours(1)
        else -> from.plus(Duration.between(old.from, old.until))
    }
    return old.copy(title = edit.title ?: old.title, from = from, until = until, allDay = allDay, place = edit.place ?: old.place, notes = edit.notes ?: old.notes)
}

/** A series keeps its days: its rule may name them, and moving them would need another rule. */
internal fun checkDay(old: Appointment, new: Appointment, which: Which) {
    if (old.series && which != Which.THIS && (old.from.toLocalDate() != new.from.toLocalDate() || old.allDay != new.allDay)) throw Problem("The day can only be changed for one of the series. For all of them, change it in your calendar app.")
}

/** The times when nothing in [taken] is on, as pairs of when one begins and ends, no earlier than [now]. What lasts all day doesn't count. */
internal fun freeTimes(gap: Gap, taken: List<Appointment>, now: LocalDateTime): List<Pair<LocalDateTime, LocalDateTime>> =
    generateSequence(gap.days.first) { it.plusDays(1) }.takeWhile { it <= gap.days.last }.flatMap { day ->
        val end = day.atTime(gap.until)
        var free = maxOf(day.atTime(gap.from), now)
        val found = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()
        taken.filter { !it.allDay && it.until > free && it.from < end }.sortedBy { it.from }.forEach { one ->
            found += free to one.from
            free = maxOf(free, one.until)
        }
        found += free to end
        found.filter { (from, until) -> !from.plusSeconds(gap.length.toLong()).isAfter(until) }
    }.toList()

/** The rule that calendars have for [repeat]. */
internal fun ruleFor(repeat: Repeat): String? = when (repeat) {
    Repeat.NEVER -> null
    Repeat.DAILY -> "FREQ=DAILY"
    Repeat.WEEKDAYS -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
    Repeat.WEEKLY -> "FREQ=WEEKLY"
    Repeat.MONTHLY -> "FREQ=MONTHLY"
    Repeat.YEARLY -> "FREQ=YEARLY"
}

/** [rule] with its end at [until], written as calendars write it. */
internal fun ending(rule: String, until: String): String = (rule.split(';').filter { !it.startsWith("COUNT=") && !it.startsWith("UNTIL=") && it.isNotEmpty() } + "UNTIL=$until").joinToString(";")
