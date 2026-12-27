package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.mailed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

/** Answers to invitations that are only in a mail, over the fake server. */
class MailedAnswerTest {
    private val device = TestDevice()
    private val mail = device.addMail()
    private val sent = mutableListOf<JsonObject>()
    private val events get() = device.account.events.entries

    init {
        device.account.addCalendar("Work", "work")
        device.alex.methodError = { method, arguments ->
            if (method == "CalendarEvent/set") sent += arguments
            null
        }
    }

    @Test
    fun anAnswerPutsTheEventIntoTheChosenCalendarAndTellsTheOrganizer() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)

            val result = invited.answer("Fair planning", Answer.Maybe, "work").send()

            val (id, event) = events.single()
            assertEquals(ChangeResult.Saved, result)
            assertEquals("tentative", device.myAnswer(id))
            assertEquals(setOf("work"), event.getValue("calendarIds").jsonObject.keys)
            assertEquals("u1", event.getValue("uid").jsonPrimitive.content)
            assertEquals(false, "method" in event)
            assertEquals(listOf(true), sent.map { it.tells() })
            assertEquals(emptyList(), invited.titles())
        }

    @Test
    fun theEventIsOnItsDayAtOnceAndUndoBringsTheInvitationBack() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)

            val held = invited.answer("Fair planning", Answer.Accepted)
            val whileHeld = invited.titles() to invited.onDays()
            held.undo()

            assertEquals(emptyList<String>() to listOf("Fair planning"), whileHeld)
            assertEquals(listOf("Fair planning") to emptyList(), invited.titles() to invited.onDays())
            assertEquals(emptyList(), sent)
        }

    @Test
    fun aDeclinedEventIsStoredAndStaysInView() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)

            invited.answer("Fair planning", Answer.Declined).send()

            assertEquals("declined", device.myAnswer(events.single().key))
            assertEquals(emptyList<String>() to listOf("Fair planning"), invited.titles() to invited.onDays())
        }

    @Test
    fun anAnswerGivenOfflineGoesOutLater() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            device.alex.offline = true

            val result = invited.answer("Fair planning", Answer.Accepted).send()
            val offline = Triple(result, invited.titles(), invited.onDays())
            device.alex.offline = false
            invited.calendars.sync.refresh()

            assertEquals(Triple(ChangeResult.Waiting, emptyList(), listOf("Fair planning")), offline)
            assertEquals("accepted", device.myAnswer(events.single().key))
            assertEquals(listOf("Fair planning"), invited.onDays())
        }

    @Test
    fun anAnswerWhoseReplyWasLostIsNotGivenTwice() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            device.alex.losesAnswer = { "CalendarEvent/set" in it }
            invited.answer("Fair planning", Answer.Accepted).send()

            device.alex.losesAnswer = { false }
            invited.calendars.sync.refresh()

            assertEquals(1, sent.size)
            assertEquals(listOf("Fair planning"), invited.onDays())
        }

    @Test
    fun aDeletedEventDoesNotComeBack() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            invited.answer("Fair planning", Answer.Accepted).send()
            invited.calendars.sync.refresh()

            device.account.removeEvent(events.single().key)
            mail.receive(mailed(invitation("Fair, moved"), sequence = 1), from = RUBY)
            invited.calendars.sync.refresh()

            assertEquals(emptyList<String>() to emptyList(), invited.titles() to invited.onDays())
            assertEquals(emptyList(), invited(device).titles())
        }

    @Test
    fun acceptedAndDeletedOfflineTheOrganizerHearsBoth() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            device.alex.offline = true
            invited.answer("Fair planning", Answer.Accepted).send()
            val key = invited.occurrences().single().key
            invited.repository().delete(key, SeriesScope.All).send()
            val whileOffline = invited.titles()

            device.alex.offline = false
            invited.calendars.sync.refresh()

            assertEquals(emptyList(), whileOffline)
            assertEquals(listOf(true, true), sent.map { it.tells() })
            assertEquals(emptyList(), events.toList())
            assertEquals(emptyList(), invited.titles())
        }

    @Test
    fun anAnswerInMailTakesItOffTheList() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)

            device.account.putEvent(mailed(invitation("Fair planning")).stored("accepted"))
            invited.calendars.sync.refresh()

            assertEquals(emptyList(), invited.titles())
            assertEquals(listOf("Fair planning"), invited.onDays())
        }

    @Test
    fun anAnswerAfterOneInMailChangesThatEvent() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            val id = device.account.putEvent(mailed(invitation("Fair planning")).stored("accepted"))

            val result = invited.answer("Fair planning", Answer.Declined).send()
            invited.calendars.sync.refresh()

            assertEquals(ChangeResult.Saved, result)
            assertEquals("declined", device.myAnswer(id))
            assertEquals(1, events.size)
            assertEquals(listOf("Fair planning"), invited.onDays())
        }

    @Test
    fun anEventThatCameWhileTheAnswerWasHeldShowsOnce() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            val held = invited.answer("Fair planning", Answer.Accepted)
            device.account.putEvent(mailed(invitation("Fair planning")).stored("accepted"))
            invited.calendars.sync.refresh()
            val whileHeld = invited.onDays()

            held.send()
            invited.calendars.sync.refresh()

            assertEquals(listOf("Fair planning"), whileHeld)
            assertEquals(listOf("Fair planning"), invited.onDays())
            assertEquals(emptyList(), sent)
        }

    @Test
    fun aRefusedAnswerBringsTheInvitationBack() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            device.alex.setError = { method, _ -> "forbidden".takeIf { method == "CalendarEvent/set" } }

            val result = invited.answer("Fair planning", Answer.Accepted).send()

            assertEquals(ChangeResult.Refused, result)
            assertEquals(listOf("Fair planning") to emptyList(), invited.titles() to invited.onDays())
        }

    @Test
    fun anOfflineAnswerIsDroppedOnceTheMeetingIsCalledOff() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            device.alex.offline = true
            invited.answer("Fair planning", Answer.Accepted).send()
            callOff("Fair planning")

            device.alex.offline = false
            invited.calendars.sync.refresh()

            assertEquals(emptyList(), sent)
            assertEquals(emptyList<String>() to emptyList(), invited.titles() to invited.onDays())
        }

    @Test
    fun aHeldAnswerIsDroppedOnceASyncReadTheCancellation() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            val held = invited.answer("Fair planning", Answer.Accepted)
            callOff("Fair planning")
            invited.calendars.sync.refresh()

            assertEquals(ChangeResult.Refused, held.send())
            assertEquals(emptyList(), sent)
            assertEquals(emptyList(), invited.onDays())
        }

    private fun callOff(title: String) {
        mail.receive(mailed(invitation(title), method = "cancel", sequence = 1), from = RUBY)
    }

    @Test
    fun aSeriesIsAnsweredAsAWhole() =
        runTest {
            val weekly = "recurrenceRule" to JsonObject(mapOf("frequency" to JsonPrimitive("weekly")))
            mail.invite("Weekly", more = arrayOf(weekly))
            val invited = invited(device)
            val key = invited.pending("Weekly")

            invited.repository.answer(key, Answer.Accepted, ALEX_HOME, SeriesScope.This).send()

            assertEquals("2026-03-02T10:00:00", key.recurrenceId)
            assertEquals("accepted", device.myAnswer(events.single().key))
            assertEquals(5, invited.onDays().size)
        }

    private suspend fun Invited.answer(
        title: String,
        answer: Answer,
        calendar: String = "home",
    ): HeldChange = repository.answer(pending(title), answer, CalendarKey(ALEX_ACCOUNT, calendar))

    private fun Invited.repository() = StoredEventRepository(calendars, NOW, EmptyCoroutineContext)

    private suspend fun Invited.occurrences() =
        repository().occurrences(LocalDate(2026, 3, 1)..LocalDate(2026, 3, 31)).first()

    private suspend fun Invited.onDays(): List<String> = occurrences().map { it.title }

    private fun JsonObject.tells() = this["sendSchedulingMessages"] == JsonPrimitive(true)
}
