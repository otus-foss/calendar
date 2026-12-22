package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.people.domain.Answer
import kotlin.test.Test
import kotlin.test.assertEquals

class InvitationStateTest {
    private val work = CalendarKey(AccountKey("alex@studio.test", "studio"), "work")
    private val gallery = work.copy(id = "gallery")
    private val sent = mutableListOf<Pair<Answer, CalendarKey>>()
    private var left = 0
    private val state = InvitationState({ answer, calendar -> sent += answer to calendar }, { left++ })

    @Test
    fun aSecondTapWhileThePageLeavesSendsNothing() {
        state.answer(Answer.Accepted, work, current = null, kept = work)
        state.answer(Answer.Declined, work, current = null, kept = work)

        assertEquals(listOf(Answer.Accepted to work), sent)
        assertEquals(1, left)
    }

    @Test
    fun theAnswerAlreadyGivenChangesNothing() {
        state.answer(Answer.Accepted, work, current = Answer.Accepted, kept = work)

        assertEquals(emptyList(), sent)
        assertEquals(0, left)
    }

    @Test
    fun anotherAnswerChangesTheOneGiven() {
        state.answer(Answer.Maybe, work, current = Answer.Accepted, kept = work)

        assertEquals(listOf(Answer.Maybe to work), sent)
    }

    @Test
    fun theSameAnswerMovesTheEventToAnotherCalendar() {
        state.answer(Answer.Accepted, gallery, current = Answer.Accepted, kept = work)

        assertEquals(listOf(Answer.Accepted to gallery), sent)
    }

    @Test
    fun anInvitationThatGoesAfterItsAnswerDoesNotLeaveTwice() {
        state.answer(Answer.Accepted, work, current = null, kept = work)
        state.close()

        assertEquals(1, left)
    }
}
