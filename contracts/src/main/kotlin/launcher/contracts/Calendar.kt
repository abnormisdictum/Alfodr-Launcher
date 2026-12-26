package launcher.contracts

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Something in the person's calendar, in the phone's own time. [until] is when it is over. [remind] is how many minutes before
 * it to remind, or null for what the calendar does by itself. One that was read has its [event] number, its [calendar], and
 * whether it is one of a [series].
 */
data class Appointment(
    val title: String, val from: LocalDateTime, val until: LocalDateTime, val allDay: Boolean = false, val place: String = "", val notes: String = "",
    val remind: Int? = null, val repeat: Repeat = Repeat.NEVER, val event: Long = 0, val calendar: Long = 0, val series: Boolean = false,
)

/** How often a new appointment comes back. */
enum class Repeat(val words: String) { NEVER("Never"), DAILY("Every day"), WEEKDAYS("Every weekday"), WEEKLY("Every week"), MONTHLY("Every month"), YEARLY("Every year") }

/** Which of a series of appointments. */
enum class Which(val words: String) { THIS("Only this one"), LATER("This and all later ones"), ALL("All of them") }

/** What is to be different about an appointment. What is null stays as it is. [length] is in seconds. */
data class Edit(val title: String? = null, val day: LocalDate? = null, val time: LocalTime? = null, val length: Int? = null, val place: String? = null, val notes: String? = null)

/** What the person answers to an invitation. */
enum class Going(val words: String) { YES("Accept"), NO("Decline"), MAYBE("Maybe") }

/** A calendar on the phone, the [account] it is from, and the [source] that put it there, such as DAVx5. Without [synced], Android doesn't keep its events here. */
data class OwnCalendar(val id: Long, val name: String, val account: String = "", val synced: Boolean = true, val writable: Boolean = true, val source: String = "")

/** The days from [first] to [last], both included. */
data class Days(val first: LocalDate, val last: LocalDate = first)

/** A free time that somebody looks for: at least [length] seconds, between [from] and [until] on each of [days]. */
data class Gap(val days: Days, val length: Int, val from: LocalTime, val until: LocalTime)
