package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.data.Participation
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.core.jmap.calendars.CalendarEvent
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

            val held = invited.repository.answer(occurrence(id), Answer.Accepted, ALEX_HOME)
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

            val result = invited(device).repository.answer(occurrence(id), Answer.Maybe, work).send()

            assertEquals(ChangeResult.Saved, result)
            assertEquals("tentative", device.myAnswer(id))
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
    fun aWaitingAnswerNeverGoesToTheGuestWhoTookTheKey() =
        runTest {
            val id = device.account.putEvent(invitation("Fair planning"))
            val invited = invited(device)
            device.alex.offline = true
            invited.repository.answer(occurrence(id), Answer.Declined, ALEX_HOME).send()
            device.account.putEvent(invitation("Fair planning", me = "eli@studio.test"), id)

            device.alex.offline = false
            invited.calendars.sync.refresh()

            assertEquals("needs-action", device.myAnswer(id))
            assertEquals(emptyList(), sent)
        }

    @Test
    fun anAnswerCanBeChanged() =
        runTest {
            val id = device.account.putEvent(invitation("Fair planning"))
            val repository = invited(device).repository
            repository.answer(occurrence(id), Answer.Accepted, ALEX_HOME).send()

            repository.answer(occurrence(id), Answer.Declined, ALEX_HOME).send()

            assertEquals("declined", device.myAnswer(id))
            assertEquals(setOf("home"), calendarsOf(id))
        }

    @Test
    fun anInvitationThatNamesTheUserByEmailCanBeAnswered() =
        runTest {
            val me =
                mapOf(
                    "calendarAddress" to JsonPrimitive("urn:uuid:7f6c"),
                    "email" to JsonPrimitive(ME),
                    "participationStatus" to JsonPrimitive("needs-action"),
                )
            val people = mapOf("o" to participant(RUBY, "accepted", owner = true), "a" to JsonObject(me))
            val id =
                device.account.putEvent(
                    invitation("Fair planning", more = arrayOf("participants" to JsonObject(people))),
                )
            val invited = invited(device)

            val result = invited.repository.answer(occurrence(id), Answer.Declined, ALEX_HOME).send()

            assertEquals(ChangeResult.Saved, result)
            assertEquals("declined", device.myAnswer(id))
        }

    @Test
    fun anAnswerToAnEventThatDoesNotAskTheUserIsRefused() =
        runTest {
            val people = mapOf("o" to participant(RUBY, "accepted", owner = true))
            val id =
                device.account.putEvent(
                    invitation("Fair planning", more = arrayOf("participants" to JsonObject(people))),
                )

            val result = invited(device).repository.answer(occurrence(id), Answer.Accepted, work).send()

            assertEquals(ChangeResult.Refused, result)
            assertEquals(emptyList(), sent)
            assertEquals(setOf("home"), calendarsOf(id))
        }

    @Test
    fun anAnswerToAnEventThatIsGoneIsRefused() =
        runTest {
            val result = invited(device).repository.answer(occurrence("gone"), Answer.Accepted, ALEX_HOME).send()

            assertEquals(ChangeResult.Refused, result)
        }

    private fun calendarsOf(id: String): Set<String> =
        device.account.events
            .getValue(id)
            .getValue("calendarIds")
            .jsonObject.keys

    @Test
    fun aGuestWhoGivesTheUsersAddressAsTheirEmailIsNotTheUser() {
        val participants =
            """{"participants": {
                "ruby": {"name": "Ruby", "calendarAddress": "mailto:ruby@example.org", "email": "ada@example.org"},
                "ada": {"name": "Ada", "calendarAddress": "mailto:ada@example.org"}}}"""
        val event = CalendarEvent(JmapJson.parseToJsonElement(participants).jsonObject)

        val seen = Participation(event, listOf("ada@example.org"))

        assertEquals("Ada", seen.mine?.name)
        assertEquals(listOf("Ada"), seen.people().filter { it.me }.map { it.person.name })
    }
}
