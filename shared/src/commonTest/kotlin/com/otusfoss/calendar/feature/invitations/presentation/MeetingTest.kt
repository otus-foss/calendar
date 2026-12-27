package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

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

    private fun meeting(vararg others: Occurrence): Meeting {
        val own = occurrence("alex@studio.test", "planning")
        return Meeting(EventDetails(own), state, listOf(own) + others, emptyMap(), DeviceClock())
    }

    @Test
    fun aCopyInAnotherAccountIsNeitherInTheUsersColumnNorAClash() {
        val meeting = meeting(occurrence("alex@home.test", "planning"))

        assertFalse(meeting.attendance.userBusy)
        assertEquals(emptyList(), meeting.columns().single().blocks)
    }

    @Test
    fun anotherEventThatLooksTheSameStays() {
        val meeting = meeting(occurrence("alex@home.test", "lunch"), occurrence("alex@cal.test", uid = null))

        assertEquals(true, meeting.attendance.userBusy)
        assertEquals(
            2,
            meeting
                .columns()
                .single()
                .blocks.size,
        )
    }

    @Test
    fun anEventOfACalendarThatDoesNotCountStaysOutOfTheUsersColumn() {
        val meeting = meeting(occurrence("alex@home.test", "dentist").copy(busy = false, counted = false))

        assertEquals(emptyList(), meeting.columns().single().blocks)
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
        state.own = setOf("alex@studio.test")

        state.type("alex@studio.test")

        assertFalse(meeting().canSend)
    }
}
