package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.people.domain.Answer
import kotlin.test.Test
import kotlin.test.assertEquals

class InvitationStateTest {
    private val work = CalendarKey(AccountKey("alex@studio.test", "studio"), "work")
    private val sent = mutableListOf<Pair<Answer, CalendarKey>>()
    private var left = 0
    private val state = InvitationState({ answer, calendar -> sent += answer to calendar }, { left++ })

    @Test
    fun aSecondTapWhileThePageLeavesSendsNothing() {
        state.answer(Answer.Accepted, work)
        state.answer(Answer.Declined, work)

        assertEquals(listOf(Answer.Accepted to work), sent)
        assertEquals(1, left)
    }

    @Test
    fun anInvitationThatGoesAfterItsAnswerDoesNotLeaveTwice() {
        state.answer(Answer.Accepted, work)
        state.close()

        assertEquals(1, left)
    }
}
