package launcher.calendar

import java.time.LocalDate
import java.time.LocalTime
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.Edit
import launcher.contracts.Gap
import launcher.contracts.Problem
import launcher.contracts.Which
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlanningTest {
    private val day = LocalDate.of(2026, 12, 28)
    private val dentist = Appointment("Dentist", day.atTime(9, 0), day.atTime(9, 30), place = "High Street", event = 3)

    @Test fun `moves one and keeps its length`() {
        assertEquals(dentist.copy(from = day.plusDays(1).atTime(9, 0), until = day.plusDays(1).atTime(9, 30)), changed(dentist, Edit(day = day.plusDays(1))))
        assertEquals(dentist.copy(from = day.atTime(14, 0), until = day.atTime(15, 0)), changed(dentist, Edit(time = LocalTime.of(14, 0), length = 3600)))
        assertEquals(dentist.copy(place = ""), changed(dentist, Edit(place = "")))
    }

    @Test fun `gives a whole day a time`() {
        val holiday = Appointment("Trip", day.atStartOfDay(), day.plusDays(2).atStartOfDay(), allDay = true)
        assertEquals(day.plusDays(3).plusDays(2).atStartOfDay(), changed(holiday, Edit(day = day.plusDays(3))).until)
        assertEquals(Appointment("Trip", day.atTime(8, 0), day.atTime(9, 0)), changed(holiday, Edit(time = LocalTime.of(8, 0))))
    }

    @Test fun `moves only one of a series to another day`() {
        val weekly = dentist.copy(series = true)
        val moved = changed(weekly, Edit(day = day.plusDays(1)))
        checkDay(weekly, moved, Which.THIS)
        assertThrows(Problem::class.java) { checkDay(weekly, moved, Which.ALL) }
        checkDay(weekly, changed(weekly, Edit(time = LocalTime.of(10, 0))), Which.LATER)
    }

    @Test fun `finds the free times between what overlaps`() {
        val taken = listOf(dentist, Appointment("Call", day.atTime(9, 15), day.atTime(11, 0)), Appointment("Lunch", day.atTime(12, 0), day.atTime(13, 0)), Appointment("Holiday", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true))
        val gap = Gap(Days(day), 3600, LocalTime.of(8, 30), LocalTime.of(14, 0))
        assertEquals(listOf(day.atTime(11, 0) to day.atTime(12, 0), day.atTime(13, 0) to day.atTime(14, 0)), freeTimes(gap, taken, now = day.atStartOfDay()))
        assertEquals(emptyList<Any>(), freeTimes(gap, taken, now = day.atTime(13, 30)))
    }

    @Test fun `ends a series anew`() {
        assertEquals("FREQ=WEEKLY;BYDAY=MO;UNTIL=20261227T080000Z", ending("FREQ=WEEKLY;COUNT=10;BYDAY=MO", "20261227T080000Z"))
        assertEquals("FREQ=DAILY;UNTIL=20261227", ending("FREQ=DAILY;UNTIL=20300101", "20261227"))
    }
}
