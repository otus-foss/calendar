package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AttendanceTest {
    private val studio = AccountKey("alex@studio.test", "studio")
    private val nina = Person("nina@studio.test", "Nina Rossi")
    private val eli = Person("eli@studio.test", "Eli Baum")
    private val mara = Person("mara@studio.test", "Mara König")
    private val meeting = time(11, 0, 12, 0)

    @Test
    fun eachPersonIsBusyFreeOrUnknown() {
        val known =
            mapOf(
                nina to Availability.Known(emptyList()),
                eli to Availability.Known(listOf(time(11, 30, 13, 0))),
            )

        val at = attendance(meeting, own = emptyList(), listOf(nina, eli, mara), known)

        assertEquals(mapOf(eli to meeting.start.withTime(11, 30)), at.busy)
        assertEquals(listOf(nina), at.free)
        assertEquals(listOf(mara), at.unknown)
    }

    @Test
    fun anOwnEventThatDoesNotKeepBusyAndTheMeetingItselfDoNotCount() {
        val own = listOf(occurrence("lunch", busy = false), occurrence("meeting", busy = true))

        assertTrue(ownBusyTimes(own, occurrence("meeting", busy = true)).isEmpty())
        assertEquals(listOf(meeting), ownBusyTimes(own, occurrence("other", busy = true)))
    }

    @Test
    fun anOwnWholeDayEventFillsNoHoursOfATimedMeeting() {
        val whole = EventTime.wholeDays(meeting.start.date)
        val fair = occurrence("fair", busy = true).copy(time = whole)
        val call = occurrence("call", busy = true)

        assertEquals(listOf(meeting), ownBusyTimes(listOf(fair, call), occurrence("meeting", busy = true)))
        val wholeMeeting = occurrence("meeting", busy = true).copy(time = whole)
        assertEquals(listOf(whole), ownBusyTimes(listOf(fair, call), wholeMeeting))
    }

    @Test
    fun theMeetingDoesNotMakeItsOwnGuestsBusy() {
        val known = mapOf<Person, Availability>(eli to Availability.Known(listOf(meeting)))

        assertEquals(Availability.Known(emptyList()), known.without(setOf(meeting), setOf(eli))[eli])
        assertEquals(known[eli], known.without(setOf(meeting), setOf(nina))[eli])
    }

    @Test
    fun whatTouchesOrOverlapsTheMeetingStillCounts() {
        // A server joins periods that touch or overlap, so the meeting arrives inside a longer one.
        val known =
            mapOf<Person, Availability>(
                eli to Availability.Known(listOf(time(11, 0, 13, 0))),
                nina to Availability.Known(listOf(time(10, 0, 12, 0))),
                mara to Availability.Known(listOf(time(10, 30, 12, 30))),
            )

        val left = known.without(setOf(meeting), setOf(eli, nina, mara))

        assertEquals(Availability.Known(listOf(time(12, 0, 13, 0))), left[eli])
        assertEquals(Availability.Known(listOf(time(10, 0, 11, 0))), left[nina])
        assertEquals(Availability.Known(listOf(time(10, 30, 11, 0), time(12, 0, 12, 30))), left[mara])
        assertTrue(attendance(meeting, own = emptyList(), listOf(eli, nina, mara), left).busy.isEmpty())
    }

    @Test
    fun aClashInsideTheMeetingStaysWhenTheServerDoesNotCountTheMeeting() {
        val known = mapOf<Person, Availability>(eli to Availability.Known(listOf(time(11, 30, 12, 0))))

        assertEquals(known, known.without(setOf(meeting), setOf(eli)))
    }

    private fun LocalDateTime.withTime(
        hour: Int,
        minute: Int,
    ) = LocalDateTime(year, month, day, hour, minute)

    private fun time(
        hour: Int,
        minute: Int,
        endHour: Int,
        endMinute: Int,
    ) = EventTime(LocalDateTime(2026, 10, 14, hour, minute), LocalDateTime(2026, 10, 14, endHour, endMinute))

    private fun occurrence(
        id: String,
        busy: Boolean,
    ) = Occurrence(
        key = OccurrenceKey(EventKey(studio, id), null),
        calendar = CalendarKey(studio, "work"),
        title = id,
        time = meeting,
        busy = busy,
    )
}
