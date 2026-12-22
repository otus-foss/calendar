package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class InvitationAnswerTest {
    private val device = TestDevice()
    private val sent = mutableListOf<JsonObject>()
    private val work = CalendarKey(ALEX_ACCOUNT, "work")

    init {
        device.account.addCalendar("Work", "work")
        device.alex.methodError = { method, arguments ->
            if (method == "CalendarEvent/set") sent += arguments
            null
        }
    }

    @Test
    fun anAnswerShowsAtOnceAndUndoBringsTheInvitationBack() =
        runTest {
            val id = device.account.putEvent(invitation("Fair planning"))
            val invited = invited(device)

            val held = invited.repository.answer(event(id), Answer.Accepted, ALEX_HOME)
            val whileHeld = invited.titles()
            held.undo()

            assertEquals(emptyList(), whileHeld)
            assertEquals(listOf("Fair planning"), invited.titles())
            assertEquals(emptyList(), sent)
        }

    @Test
    fun aSentAnswerTellsTheOrganizerAndMovesTheEvent() =
        runTest {
            val id = device.account.putEvent(invitation("Fair planning"))

            val result = invited(device).repository.answer(event(id), Answer.Maybe, work).send()

            assertEquals(ChangeResult.Saved, result)
            assertEquals("tentative", myAnswer(id))
            assertEquals(setOf("work"), calendarsOf(id))
            assertEquals(
                "true",
                sent
                    .single()
                    .getValue("sendSchedulingMessages")
                    .jsonPrimitive.content,
            )
        }

    @Test
    fun anAnswerCanBeChanged() =
        runTest {
            val id = device.account.putEvent(invitation("Fair planning"))
            val repository = invited(device).repository
            repository.answer(event(id), Answer.Accepted, ALEX_HOME).send()

            repository.answer(event(id), Answer.Declined, ALEX_HOME).send()

            assertEquals("declined", myAnswer(id))
            assertEquals(setOf("home"), calendarsOf(id))
        }

    @Test
    fun anAnswerForASeriesDropsThoseOfSingleOccurrences() =
        runTest {
            val override = mapOf("participants/a/participationStatus" to JsonPrimitive("declined"))
            val id =
                device.account.putEvent(
                    invitation(
                        "Standup",
                        more =
                            arrayOf(
                                "recurrenceRule" to JsonObject(mapOf("frequency" to JsonPrimitive("weekly"))),
                                "recurrenceOverrides" to
                                    JsonObject(mapOf("2026-03-09T10:00:00" to JsonObject(override))),
                            ),
                    ),
                )

            invited(device).repository.answer(event(id), Answer.Accepted, ALEX_HOME).send()

            val overrides =
                device.account.events
                    .getValue(id)
                    .getValue("recurrenceOverrides")
                    .jsonObject
            assertEquals(emptySet(), overrides.getValue("2026-03-09T10:00:00").jsonObject.keys)
        }

    @Test
    fun anAnswerToAnEventThatIsGoneIsRefused() =
        runTest {
            val result = invited(device).repository.answer(event("gone"), Answer.Accepted, ALEX_HOME).send()

            assertEquals(ChangeResult.Refused, result)
        }

    private fun event(id: String) = EventKey(ALEX_ACCOUNT, id)

    private fun myAnswer(id: String): String =
        device.account.events
            .getValue(id)
            .getValue("participants")
            .jsonObject
            .getValue("a")
            .jsonObject
            .getValue("participationStatus")
            .jsonPrimitive.content

    private fun calendarsOf(id: String): Set<String> =
        device.account.events
            .getValue(id)
            .getValue("calendarIds")
            .jsonObject.keys
}
