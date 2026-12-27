package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** Answers to a weekly series on Mondays at 10:00, for all of it or for one of its dates. */
class SeriesAnswerTest {
    private val device = TestDevice()
    private val weekly = "recurrenceRule" to JsonObject(mapOf("frequency" to JsonPrimitive("weekly")))

    @Test
    fun anAnswerForASeriesReplacesThoseOfSingleOccurrences() =
        runTest {
            val override = mapOf(MY_ANSWER to JsonPrimitive("declined"))
            val id =
                device.account.putEvent(
                    invitation(
                        "Standup",
                        more =
                            arrayOf(
                                weekly,
                                "recurrenceOverrides" to JsonObject(mapOf(SECOND to JsonObject(override))),
                            ),
                    ),
                )

            invited(device).repository.answer(occurrence(id, FIRST), Answer.Accepted, ALEX_HOME).send()

            assertEquals("accepted", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "accepted"), toldAnswers(id))
            assertEquals(emptyMap(), ownAnswers(id))
        }

    @Test
    fun aListAnswerForADateTheOrganizerTookBackChangesNoOtherDate() =
        runTest {
            val others = participant(RUBY, "accepted", owner = true)
            val asked = JsonObject(mapOf("o" to others, "a" to participant(ME, "needs-action")))

            fun series(vararg dates: String) =
                invitation(
                    "Standup",
                    more =
                        arrayOf(
                            "participants" to JsonObject(mapOf("o" to others)),
                            weekly,
                            "recurrenceOverrides" to
                                JsonObject(dates.associateWith { JsonObject(mapOf("participants" to asked)) }),
                        ),
                )
            val id = device.account.putEvent(series(FIRST, SECOND))
            val invited = invited(device)
            device.account.putEvent(series(SECOND), id)
            invited.calendars.sync.refresh()

            val result = invited.repository.answer(occurrence(id, FIRST), Answer.Declined, ALEX_HOME).send()

            assertEquals(ChangeResult.Refused, result)
            assertEquals(listOf("Standup"), invited.titles())
        }

    @Test
    fun anInvitationToOneDateAloneCanBeAnswered() =
        runTest {
            val others = participant(RUBY, "accepted", owner = true)
            val asked = JsonObject(mapOf("o" to others, "a" to participant(ME, "needs-action")))
            val id =
                device.account.putEvent(
                    invitation(
                        "Standup",
                        more =
                            arrayOf(
                                "participants" to JsonObject(mapOf("o" to others)),
                                weekly,
                                "recurrenceOverrides" to
                                    JsonObject(mapOf(SECOND to JsonObject(mapOf("participants" to asked)))),
                            ),
                    ),
                )
            val invited = invited(device)

            val result = invited.repository.answer(occurrence(id, SECOND), Answer.Accepted, ALEX_HOME).send()

            assertEquals(ChangeResult.Saved, result)
            val mine =
                device.account.events
                    .getValue(id)
                    .getValue("recurrenceOverrides")
                    .jsonObject
                    .getValue(SECOND)
                    .jsonObject
                    .getValue("participants/a")
                    .jsonObject
            assertEquals("accepted", mine.getValue("participationStatus").jsonPrimitive.content)
            assertEquals(emptyList(), invited.titles())
        }

    @Test
    fun aMovedDateOfAnAcceptedSeriesIsDeclinedAlone() =
        runTest {
            val id = acceptedSeries(SECOND to "needs-action", THIRD to "needs-action")
            val invited = invited(device)

            invited.repository.answer(occurrence(id, SECOND), Answer.Declined, ALEX_HOME).send()

            assertEquals("accepted", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "declined", THIRD to "needs-action"), ownAnswers(id))
            assertEquals(listOf(THIRD), invited.waiting())
        }

    @Test
    fun theOrganizerHearsThatAMovedDateIsAcceptedLikeItsSeries() =
        runTest {
            val id = acceptedSeries(SECOND to "needs-action")
            val invited = invited(device)

            invited.repository.answer(occurrence(id, SECOND), Answer.Accepted, ALEX_HOME).send()

            assertEquals(mapOf(SECOND to "accepted"), toldAnswers(id))
            assertEquals(emptyMap(), ownAnswers(id))
            assertEquals(emptyList(), invited.waiting())
        }

    // Accepted like its series, it has no answer of its own. Its time still tells that it was asked by itself.
    @Test
    fun aMovedDateThatWasAcceptedIsDeclinedAlone() =
        runTest {
            val id = series("accepted", SECOND to override("needs-action", "start" to "2026-03-10T15:00:00"))
            val invited = invited(device)
            invited.repository.answer(occurrence(id, SECOND), Answer.Accepted, ALEX_HOME).send()

            invited.repository.answer(occurrence(id, SECOND), Answer.Declined, ALEX_HOME).send()

            assertEquals("accepted", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "declined"), ownAnswers(id))
        }

    @Test
    fun aDateThatTakesLongerIsDeclinedAlone() =
        runTest {
            val id = series("accepted", SECOND to override("accepted", "duration" to "PT3H"))

            invited(device).repository.answer(occurrence(id, SECOND), Answer.Declined, ALEX_HOME).send()

            assertEquals("accepted", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "declined"), ownAnswers(id))
        }

    @Test
    fun theFirstAnswerIsForTheWholeSeriesAlsoFromAMovedDate() =
        runTest {
            val id = series("needs-action", SECOND to override("needs-action", "start" to "2026-03-10T15:00:00"))

            invited(device).repository.answer(occurrence(id, SECOND), Answer.Accepted, ALEX_HOME).send()

            assertEquals("accepted", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "accepted"), toldAnswers(id))
            assertEquals(emptyMap(), ownAnswers(id))
        }

    @Test
    fun aDateAnsweredByItselfChangesByItselfAgain() =
        runTest {
            val id = acceptedSeries(SECOND to "declined", THIRD to "tentative")

            invited(device).repository.answer(occurrence(id, SECOND), Answer.Maybe, ALEX_HOME).send()

            assertEquals("accepted", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "tentative", THIRD to "tentative"), ownAnswers(id))
        }

    @Test
    fun anAnswerFromADateLikeItsSeriesIsForAllOfThem() =
        runTest {
            val id = acceptedSeries()

            invited(device).repository.answer(occurrence(id, SECOND), Answer.Declined, ALEX_HOME).send()

            assertEquals("declined", device.myAnswer(id))
            assertEquals(emptyMap(), ownAnswers(id))
        }

    @Test
    fun oneWeekOfAnAcceptedSeriesIsDeclinedAndAcceptedAgain() =
        runTest {
            val id = acceptedSeries()
            val repository = invited(device).repository

            repository.answer(occurrence(id, SECOND), Answer.Declined, ALEX_HOME, SeriesScope.This).send()
            assertEquals("accepted", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "declined"), ownAnswers(id))

            repository.answer(occurrence(id, SECOND), Answer.Accepted, ALEX_HOME, SeriesScope.This).send()
            assertEquals(mapOf(SECOND to "accepted"), toldAnswers(id))
            assertEquals(emptyMap(), ownAnswers(id))
        }

    @Test
    fun aDateAcceptedAgainWhoseReplyWasLostIsNotSentTwice() =
        runTest {
            val id = acceptedSeries(SECOND to "declined")
            val invited = invited(device)
            device.alex.losesAnswer = { "CalendarEvent/set" in it }
            invited.repository.answer(occurrence(id, SECOND), Answer.Accepted, ALEX_HOME, SeriesScope.This).send()
            device.alex.losesAnswer = { false }
            device.alex.requests.clear()

            invited.calendars.sync.refresh()

            assertEquals(0, device.alex.calls("CalendarEvent/set"))
            assertEquals(emptyMap(), ownAnswers(id))
        }

    @Test
    fun oneWeekIsAcceptedWhileTheOthersStillWait() =
        runTest {
            val id = series("needs-action")
            val invited = invited(device)

            invited.repository.answer(occurrence(id, FIRST), Answer.Accepted, ALEX_HOME, SeriesScope.This).send()

            assertEquals("needs-action", device.myAnswer(id))
            assertEquals(mapOf(FIRST to "accepted"), ownAnswers(id))
            assertEquals(listOf(SECOND), invited.waiting())
        }

    @Test
    fun anAnswerForAllFromAWeekAnsweredByItselfReachesTheOthers() =
        runTest {
            val id = acceptedSeries(SECOND to "declined")
            val repository = invited(device).repository

            repository.answer(occurrence(id, SECOND), Answer.Maybe, ALEX_HOME, SeriesScope.All).send()

            assertEquals("tentative", device.myAnswer(id))
            assertEquals(mapOf(SECOND to "tentative"), toldAnswers(id))
            assertEquals(emptyMap(), ownAnswers(id))
        }

    @Test
    fun anAnswerForADateThatIsGoneIsRefused() =
        runTest {
            val id = acceptedSeries()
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
            val id = series("needs-action")

            val result = invited(device).repository.answer(occurrence(id), Answer.Declined, ALEX_HOME).send()

            assertEquals(ChangeResult.Refused, result)
            assertEquals("needs-action", device.myAnswer(id))
        }

    /** Ruby's weekly series, which the user accepted. [own] is their answer to single dates. */
    private fun acceptedSeries(vararg own: Pair<String, String>): String =
        series("accepted", *own.map { (date, answer) -> date to override(answer) }.toTypedArray())

    /** Ruby's weekly series with the user's [answer], and its [overrides]. */
    private fun series(
        answer: String,
        vararg overrides: Pair<String, JsonObject>,
    ): String {
        val dates = "recurrenceOverrides" to JsonObject(overrides.toMap())
        return device.account.putEvent(invitation("Standup", answer = answer, more = arrayOf(weekly, dates)))
    }

    /** One date with the user's [answer] to it, and what [more] it says. */
    private fun override(
        answer: String,
        vararg more: Pair<String, String>,
    ) = JsonObject((more.toMap() + (MY_ANSWER to answer)).mapValues { JsonPrimitive(it.value) })

    private suspend fun Invited.waiting(): List<String?> =
        repository.pending.first().map { it.event.occurrence.key.recurrenceId }

    /** The user's answers to single dates that differ from the series', which is all the server keeps. */
    private fun ownAnswers(id: String): Map<String, String> = answersToDates(device.account.events.getValue(id))

    /** The user's answers to single dates as they sent them. Only those reach the organizer. */
    private fun toldAnswers(id: String): Map<String, String> = answersToDates(device.account.written.getValue(id))

    private fun answersToDates(event: JsonObject): Map<String, String> =
        (event["recurrenceOverrides"] as? JsonObject)
            .orEmpty()
            .mapValues { it.value.jsonObject[MY_ANSWER] }
            .filterValues { it != null }
            .mapValues { (_, answer) -> checkNotNull(answer).jsonPrimitive.content }
}

// The dates of a weekly series from the invitation's start.
private const val FIRST = "2026-03-02T10:00:00"
private const val SECOND = "2026-03-09T10:00:00"
private const val THIRD = "2026-03-16T10:00:00"

/** Where an override holds the user's answer. */
private const val MY_ANSWER = "participants/a/participationStatus"
