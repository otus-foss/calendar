package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Answers to a date or an event that is no longer what the user saw. */
class RefusedSeriesAnswerTest {
    private val device = TestDevice()

    @Test
    fun aListAnswerForADateTheOrganizerTookBackChangesNoOtherDate() =
        runTest {
            val id = device.account.putEvent(askedForDatesAlone(FIRST, SECOND))
            val invited = invited(device)
            device.account.putEvent(askedForDatesAlone(SECOND), id)
            invited.calendars.sync.refresh()

            val result = invited.repository.answer(occurrence(id, FIRST), Answer.Declined, ALEX_HOME).send()

            assertEquals(ChangeResult.Refused, result)
            assertEquals(listOf("Standup"), invited.titles())
        }

    @Test
    fun anAnswerForADateThatIsGoneIsRefused() =
        runTest {
            val id = device.account.putEvent(invitation("Standup", answer = "accepted", more = arrayOf(WEEKLY)))
            val between = "2026-03-10T10:00:00"

            val result = invited(device).repository.answer(occurrence(id, between), Answer.Declined, ALEX_HOME).send()

            assertEquals(ChangeResult.Refused, result)
            assertEquals("accepted", device.myAnswer(id))
        }

    @Test
    fun aDateTheSeriesEndedBeforeIsNotAnsweredOnTheOneThatIsLeft() =
        runTest {
            val id = device.account.putEvent(invitation("Standup", answer = "accepted"))
            val repository = invited(device).repository

            listOf(SeriesScope.This, null).forEach { scope ->
                val result = repository.answer(occurrence(id, SECOND), Answer.Declined, ALEX_HOME, scope).send()

                assertEquals(ChangeResult.Refused, result)
            }
            assertEquals("accepted", device.myAnswer(id))
        }

    @Test
    fun anEventThatBecameASeriesIsNotAnsweredAsAWholeUnasked() =
        runTest {
            val id = device.account.putEvent(invitation("Standup", more = arrayOf(WEEKLY)))

            val result = invited(device).repository.answer(occurrence(id), Answer.Declined, ALEX_HOME).send()

            assertEquals(ChangeResult.Refused, result)
            assertEquals("needs-action", device.myAnswer(id))
        }
}
