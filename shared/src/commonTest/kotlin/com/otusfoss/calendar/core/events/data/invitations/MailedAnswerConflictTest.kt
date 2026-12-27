package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.mailed
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** An answer to a mailed invitation when the calendar has something else under its `uid` by then. */
class MailedAnswerConflictTest {
    private val device = TestDevice()
    private val mail = device.addMail()
    private val sent = mutableListOf<JsonObject>()

    init {
        device.alex.methodError = { method, arguments ->
            if (method == "CalendarEvent/set") sent += arguments
            null
        }
    }

    /** Accepts "Planning" without a connection, and reconnects once the calendar has [stored]. */
    private suspend fun TestScope.acceptedBefore(stored: JsonObject): Pair<String, Invited> {
        val app = invited(device)
        device.alex.offline = true
        assertEquals(ChangeResult.Waiting, app.accept().send())
        val id = device.account.putEvent(stored)
        device.alex.offline = false
        app.calendars.sync.refresh()
        return id to app
    }

    private suspend fun Invited.accept() = repository.answer(pending("Planning"), Answer.Accepted, ALEX_HOME)

    private fun planning(
        start: String = "2026-03-02T10:00:00",
        organizer: String = RUBY,
        sequence: Int = 0,
    ) = mailed(invitation("Planning", start, organizer = organizer), sequence = sequence)

    @Test
    fun anAnswerToOneDateLeavesTheSeriesThatCameSince() =
        runTest {
            val date = "recurrenceId" to JsonPrimitive(SECOND)
            mail.receive(mailed(invitation("Planning", "2026-03-09T11:00:00", more = arrayOf(date))), from = RUBY)
            val series = mailed(invitation("Planning", more = arrayOf(WEEKLY))).stored("tentative")

            val (id) = acceptedBefore(series)

            assertEquals(series, JsonObject(device.account.events.getValue(id) - "id"))
            assertEquals(emptyList(), sent)
        }

    @Test
    fun anAnswerIsRefusedOnceTheOrganizerTookTheUserOff() =
        runTest {
            mail.invite("Planning")
            val without = mailed(invitation("Planning", me = "lee@cal.test"), sequence = 1).stored("needs-action")
            val app = invited(device)
            val held = app.accept()
            device.account.putEvent(JsonObject(without + ("participants" to planningWithout())))

            assertEquals(ChangeResult.Refused, held.send())

            assertEquals(emptyList(), sent)
        }

    private fun planningWithout() = JsonObject(mapOf("o" to participant(RUBY, "accepted", owner = true)))

    @Test
    fun anAnswerLeavesAnotherOrganizersEventAlone() =
        runTest {
            mail.invite("Planning")

            val (id) = acceptedBefore(planning(organizer = "nina@studio.test").stored())

            assertEquals("needs-action", device.myAnswer(id))
            assertEquals(emptyList(), sent)
        }

    @Test
    fun anOldAnswerDoesNotAcceptTheNewTime() =
        runTest {
            mail.invite("Planning")

            val (id) = acceptedBefore(planning("2026-03-04T08:00:00", sequence = 1).stored("declined"))

            assertEquals("declined", device.myAnswer(id))
            assertEquals(emptyList(), sent)
        }

    @Test
    fun aRetryKeepsALaterDecline() =
        runTest {
            mail.invite("Planning")
            val app = invited(device)
            device.alex.losesAnswer = { "CalendarEvent/set" in it }
            app.accept().send()
            val id =
                device.account.events.keys
                    .single()
            device.account.putEvent(planning().stored("declined"), id)

            device.alex.losesAnswer = { false }
            app.calendars.sync.refresh()

            assertEquals("declined" to 1, device.myAnswer(id) to sent.size)
        }
}
