package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Answer
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class InvitationStateTest {
    private val work = CalendarKey(AccountKey("alex@studio.test", "studio"), "work")
    private val sent = mutableListOf<Pair<Answer, CalendarKey>>()
    private var left = 0
    private val event =
        Occurrence(
            OccurrenceKey(EventKey(work.account, "fair")),
            work,
            "Print fair",
            EventTime.wholeDays(LocalDate(2026, 10, 16)),
        )
    private val state =
        InvitationState(
            send = { _, answer, calendar, done ->
                sent += answer to calendar
                done()
            },
            leave = { left++ },
        )

    @Test
    fun aSecondTapWhileThePageLeavesSendsNothing() {
        state.answer(event, Answer.Accepted, work)
        state.answer(event, Answer.Declined, work)

        assertEquals(listOf(Answer.Accepted to work), sent)
        assertEquals(1, left)
    }

    @Test
    fun anInvitationThatGoesAfterItsAnswerDoesNotLeaveTwice() {
        state.answer(event, Answer.Accepted, work)
        state.close()

        assertEquals(1, left)
    }
}
