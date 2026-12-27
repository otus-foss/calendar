package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.people.domain.joined
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AttendanceTest {
    private val studio = AccountKey("alex@studio.test", "studio")
    private val nina = Person("nina@studio.test", "Nina Rossi")
    private val eli = Person("eli@studio.test", "Eli Baum")
    private val ruby = Person("ruby@studio.test", "Ruby Stein")
    private val meeting = time(11, 0, 12, 0)

    @Test
    fun eachPersonIsBusyFreeOrUnknown() {
        val known =
            mapOf(
                nina to Availability.Known(emptyList()),
                eli to Availability.Known(listOf(time(11, 30, 13, 0))),
            )

        val at = attendance(meeting, own = emptyList(), listOf(nina, eli, ruby), known)

        assertEquals(mapOf(eli to meeting.start.withTime(11, 30)), at.busy)
        assertEquals(listOf(nina), at.free)
        assertEquals(listOf(ruby), at.unknown)
    }

    @Test
    fun anOwnEventThatDoesNotKeepBusyAndTheMeetingItselfDoNotCount() {
        val own = listOf(occurrence("lunch", busy = false), occurrence("meeting", busy = true))

        assertTrue(ownBusyTimes(own, occurrence("meeting", busy = true)).isEmpty())
        assertEquals(listOf(meeting), ownBusyTimes(own, occurrence("other", busy = true)))
    }

    @Test
    fun anotherDateOfTheMeetingsSeriesKeepsTheUserBusy() {
        fun date(day: String) =
            occurrence("standup", busy = true).let { it.copy(key = it.key.copy(recurrenceId = day)) }

        assertEquals(listOf(meeting), ownBusyTimes(listOf(date("14"), date("15")), date("14")))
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

        assertEquals(Availability.Known(emptyList()), known.without(setOf(meeting), invited(eli))[eli])
        assertEquals(known[eli], known.without(setOf(meeting), invited(nina))[eli])
    }

    @Test
    fun whatTouchesOrOverlapsTheMeetingStillCounts() {
        // A server joins periods that touch or overlap, so the meeting arrives inside a longer one.
        val known =
            mapOf<Person, Availability>(
                eli to Availability.Known(listOf(time(11, 0, 13, 0))),
                nina to Availability.Known(listOf(time(10, 0, 12, 0))),
                ruby to Availability.Known(listOf(time(10, 30, 12, 30))),
            )

        val left = known.without(setOf(meeting), invited(eli, nina, ruby))

        assertEquals(Availability.Known(listOf(time(12, 0, 13, 0))), left[eli])
        assertEquals(Availability.Known(listOf(time(10, 0, 11, 0))), left[nina])
        assertEquals(Availability.Known(listOf(time(10, 30, 11, 0), time(12, 0, 12, 30))), left[ruby])
        assertTrue(attendance(meeting, own = emptyList(), listOf(eli, nina, ruby), left).busy.isEmpty())
    }

    @Test
    fun aClashInsideTheMeetingStaysWhenTheServerDoesNotCountTheMeeting() {
        val known = mapOf<Person, Availability>(eli to Availability.Known(listOf(time(11, 30, 12, 0))))

        assertEquals(known, known.without(setOf(meeting), invited(eli)))
    }

    @Test
    fun theMeetingAloneMakesNoGuestBusyWhateverTheyAnswered() {
        answers.forEach { assertEquals(emptyList(), left(it), "$it") }
    }

    @Test
    fun whatAGuestAgreedToAtItsTimeKeepsThemBusyUntilTheyAcceptTheMeeting() {
        val around = time(10, 0, 18, 0)

        assertEquals(listOf(around), left(null, around))
        assertEquals(listOf(around), left(Answer.Maybe, around))
        assertEquals(listOf(time(10, 0, 11, 0), time(12, 0, 18, 0)), left(Answer.Accepted, around))
    }

    @Test
    fun whatIsBeforeTheMeetingOrTouchesItStays() {
        val beside = arrayOf(time(9, 0, 10, 0), time(10, 0, 11, 0), time(12, 0, 13, 0))

        answers.forEach { assertEquals(listOf(time(9, 0, 11, 0), time(12, 0, 13, 0)), left(it, *beside), "$it") }
    }

    // Stalwart cuts an unanswered meeting short where something agreed to begins inside it.
    @Test
    fun aMeetingTheServerSaysInPartsIsStillTakenOut() {
        val over = time(11, 30, 13, 0)

        assertEquals(listOf(over), left(null, over))
        assertEquals(listOf(over), left(Answer.Maybe, over))
        assertEquals(listOf(time(12, 0, 13, 0)), left(Answer.Accepted, over))
    }

    private val answers = listOf(null, Answer.Maybe, Answer.Accepted)

    private fun invited(vararg people: Person) = people.map { Attendee(it) }

    /** What is left of Eli's busy times when they have [answer]ed the meeting and agreed to [others]. */
    private fun left(
        answer: Answer?,
        vararg others: EventTime,
    ): List<EventTime> {
        val accepted = listOfNotNull(meeting.takeIf { answer == Answer.Accepted })
        val said = Availability.Known((others.toList() + meeting).joined(), (others.toList() + accepted).joined())
        val left = mapOf<Person, Availability>(eli to said).without(setOf(meeting), listOf(Attendee(eli, answer)))
        return (left.getValue(eli) as Availability.Known).times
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
