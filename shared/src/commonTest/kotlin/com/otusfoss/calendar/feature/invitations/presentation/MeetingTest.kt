package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.presentation.components.searchDays
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class MeetingTest {
    private val time = EventTime(LocalDateTime(2026, 10, 14, 11, 0), LocalDateTime(2026, 10, 14, 12, 0))

    private fun occurrence(
        login: String,
        uid: String?,
    ): Occurrence {
        val account = AccountKey(login, "a")
        val key = OccurrenceKey(EventKey(account, login))
        return Occurrence(key, CalendarKey(account, "c"), "Planning", time, uid = uid)
    }

    private val state = InvitePeopleState(emptyList())
    private val dates = DateFormatter(DateFormatPreference.DayMonthYearDots)

    // The day after the meeting.
    private val clock =
        DeviceClock(
            object : Clock {
                override fun now(): Instant = Instant.parse("2026-10-15T09:00:00Z")
            },
        ) { TimeZone.UTC }

    private fun meeting(vararg others: Occurrence): Meeting {
        val own = occurrence("alex@studio.test", "planning")
        return Meeting(EventDetails(own), state, listOf(own) + others, emptyMap(), clock)
    }

    @Test
    fun aCopyInAnotherAccountIsNeitherInTheUsersColumnNorAClash() {
        val meeting = meeting(occurrence("alex@home.test", "planning"))

        assertFalse(meeting.attendance.userBusy)
        assertEquals(emptyList(), meeting.columns(dates).single().blocks)
    }

    @Test
    fun anotherEventThatLooksTheSameStays() {
        val meeting = meeting(occurrence("alex@home.test", "lunch"), occurrence("alex@cal.test", uid = null))

        assertEquals(true, meeting.attendance.userBusy)
        assertEquals(
            2,
            meeting
                .columns(dates)
                .single()
                .blocks.size,
        )
    }

    @Test
    fun anEventOfACalendarThatDoesNotCountStaysOutOfTheUsersColumn() {
        val meeting = meeting(occurrence("alex@home.test", "dentist").copy(busy = false, counted = false))

        assertEquals(emptyList(), meeting.columns(dates).single().blocks)
    }

    @Test
    fun aGuestWhoWasTakenOffAgainBlocksNoTime() {
        val eli = Person("eli@studio.test")
        val nina = Person("nina@studio.test")
        state.pick(eli)
        state.pick(nina)
        state.removeLast()
        val weeks = EventTime(LocalDateTime(2026, 10, 14, 0, 0), LocalDateTime(2026, 11, 14, 0, 0))
        val asked = mapOf(eli to Availability.Known(listOf(time)), nina to Availability.Known(listOf(weeks)))
        val own = occurrence("alex@studio.test", "planning")

        val meeting = Meeting(EventDetails(own), state, listOf(own), asked, clock)

        assertNotNull(meeting.nextFree)
    }

    @Test
    fun aGuestTypedByTheirCalendarAddressIsNobodyNew() {
        val eli = Attendee(Person("eli@home.test"), Answer.Accepted, calendarAddress = "eli@work.test")
        val details = EventDetails(occurrence("alex@studio.test", "planning"), people = listOf(eli))
        val line = InvitePeopleState(details.invited())
        line.calendarAddresses = details.calendarAddresses()

        line.type("Eli@work.test,")
        val meeting = Meeting(details, line, emptyList(), emptyMap(), DeviceClock())

        assertEquals(details.invited(), line.people)
        assertFalse(meeting.canSend)
    }

    @Test
    fun nobodyIsToldAboutASingleEventThatHasEnded() {
        state.type("nina@studio.test,")

        assertEquals(true, meeting().invites)
        assertFalse(meeting().delivers)
    }

    @Test
    fun aMeetingFarAheadIsAskedAboutFromItsOwnDay() {
        val far = EventTime(LocalDateTime(2028, 3, 1, 11, 0), LocalDateTime(2028, 3, 1, 12, 0))

        assertEquals(far.start.date, searchDays(far, LocalDate(2026, 10, 14)).start)
    }

    @Test
    fun theSendButtonNamesOnePersonAndCountsSeveral() {
        assertNull(meeting().sendContext(SendInvites))

        state.type("nina@studio.test,")
        assertEquals("nina", meeting().sendContext(SendInvites)?.subtitle)
        assertEquals("to nina@studio.test", meeting().sendContext(SendInvites)?.description)

        state.type("eli@studio.test")
        assertEquals("2 people", meeting().sendContext(SendInvites)?.subtitle)
    }

    @Test
    fun aChangeOfTimeIsWhatTheSendButtonSaysWhereItsLabelIsTooLong() {
        state.type("nina@studio.test,")

        val tight = meeting().sendContext(SendWords("Keep 11:00 and send", "Keep 11:00"))?.whenTight

        assertEquals("Send invites" to "Keep 11:00", tight?.title to tight?.subtitle)
    }

    @Test
    fun theUsersOwnAddressInTheFieldIsNothingToSend() {
        state.leaveOut(setOf("alex@studio.test"))

        state.type("alex@studio.test")

        assertFalse(meeting().canSend)
    }
}
