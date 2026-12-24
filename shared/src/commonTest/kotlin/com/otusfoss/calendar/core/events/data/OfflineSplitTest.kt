package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.NINA_HOME
import com.otusfoss.calendar.testing.TestDevice
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * "This and future events" without a connection, from the second week of a weekly series that starts
 * on 14 October, while another device changes the same series.
 */
class OfflineSplitTest {
    private val events = EventsDevice(TestDevice(ALEX, NINA))
    private val alex = events.device.alex
    private val nina =
        events.device.nina.accounts
            .getValue("a")
    private val server = events.server
    private lateinit var repository: StoredEventRepository

    private val cancelled = changes("excluded" to flag(true))
    private val later = changes("start" to text("2026-10-28T11:00:00"))

    private fun changes(vararg values: Pair<String, JsonElement>) = JsonObject(values.toMap())

    private suspend fun TestScope.offline(vararg extra: Pair<String, JsonElement>) {
        server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), *extra)), "s")
        repository = with(events) { synced() }
        alex.offline = true
    }

    private suspend fun split(edit: (EventDraft) -> EventDraft = { it.copy(title = "Retro") }) =
        repository.edit(repository.listed()[1], SeriesScope.Following, edit)

    private suspend fun reconnect() {
        alex.offline = false
        events.calendars.sync.refresh()
        assertEquals(false, events.calendars.sendWaiting())
    }

    private suspend fun shown() = repository.listed().map { "${it.title} ${it.time.start}" }

    private fun dates(event: JsonObject): Map<String, JsonElement> = event["recurrenceOverrides"]?.jsonObject.orEmpty()

    /** What the dates of the new series change, in [account]. */
    private fun newDates() =
        dates(
            server.events
                .filterKeys { it != "s" }
                .values
                .single(),
        )

    private fun oldDates() = dates(server.events.getValue("s"))

    @Test
    fun aDateCancelledElsewhereStaysCancelledInTheNewSeries() =
        runTest {
            offline()
            split()
            server.changeDate("s", THIRD, cancelled)

            reconnect()

            assertEquals(listOf("Standup 2026-10-14T09:30", "Retro 2026-10-21T09:30"), shown())
            assertEquals(mapOf<String, JsonElement>(THIRD to cancelled), newDates())
        }

    @Test
    fun aDateChangedElsewhereGoesAlongWithItsChange() =
        runTest {
            offline()
            split()
            server.changeDate("s", THIRD, later)

            reconnect()

            val expected = listOf("Standup 2026-10-14T09:30", "Retro 2026-10-21T09:30", "Retro 2026-10-28T11:00")
            assertEquals(expected, shown())
            assertEquals(mapOf<String, JsonElement>(THIRD to later), newDates())
            assertEquals(emptyMap(), oldDates(), "nothing stays behind in the old series")
        }

    @Test
    fun whatTheSplitChangesCountsOverAChangeElsewhere() =
        runTest {
            offline()
            split()
            server.changeDate("s", THIRD, changes("title" to text("Review")))

            reconnect()

            assertEquals(listOf("Standup", "Retro", "Retro"), repository.listed().map { it.title })
            assertEquals(emptyMap(), newDates())
            assertEquals(emptyMap(), oldDates())
        }

    @Test
    fun aCancelledDateMovesAlongWithTheNewSeries() =
        runTest {
            offline()
            split { it.copy(time = hour(21, hour = 14)) }
            server.changeDate("s", THIRD, cancelled)

            reconnect()

            assertEquals(listOf("Standup 2026-10-14T09:30", "Standup 2026-10-21T14:00"), shown())
        }

    @Test
    fun theDateOfTheSplitStaysCancelledToo() =
        runTest {
            offline()
            split()
            server.changeDate("s", SECOND, cancelled)

            reconnect()

            assertEquals(listOf("Standup 2026-10-14T09:30", "Retro 2026-10-28T09:30"), shown())
        }

    @Test
    fun aCancelledDateIsNotMadeIntoAnEventOfItsOwn() =
        runTest {
            offline(GUESTS)
            split { it.copy(repeat = Repeat.Never) }
            server.changeDate("s", SECOND, cancelled)

            reconnect()

            assertEquals(setOf("s"), server.events.keys)
            assertEquals(0, alex.calls(SET), "no guest hears of it")
        }

    @Test
    fun ownChangesBeforeTheSplitComeAlong() =
        runTest {
            offline()
            repository.edit(repository.listed()[2], SeriesScope.This) { it.copy(place = "Roof") }
            split()
            server.changeDate("s", FOURTH, cancelled)

            reconnect()

            assertEquals(listOf(null, null, "Roof"), repository.listed().map { it.place })
            assertEquals(setOf(THIRD, FOURTH), newDates().keys)
            assertEquals(emptyMap(), oldDates())
        }

    @Test
    fun theSplitWaitsForAnEarlierChangeOfTheSeries() =
        runTest {
            offline()
            repository.edit(repository.listed()[2], SeriesScope.This) { it.copy(place = "Roof") }
            split()
            alex.offline = false
            var failed = false
            alex.methodError = { method, arguments ->
                val fails = method == SET && "update" in arguments && !failed
                if (fails) failed = true
                "serverFail".takeIf { fails }
            }

            events.calendars.sendWaiting()
            assertEquals(setOf("s"), server.events.keys)
            events.calendars.sendWaiting()

            assertEquals(listOf(null, null, "Roof"), repository.listed().map { it.place })
        }

    @Test
    fun aSplitWaitsAsLongAsTheSeriesCannotBeRead() =
        runTest {
            offline(GUESTS)
            split()
            server.changeDate("s", THIRD, cancelled)
            alex.offline = false
            alex.methodError = { method, _ -> "forbidden".takeIf { method == "CalendarEvent/get" } }

            repeat(5) { assertEquals(true, events.calendars.sendWaiting()) }
            assertEquals(0, alex.calls(SET), "no guest hears of it")
            assertEquals(3, repository.listed().size, "the split still shows")

            alex.methodError = { _, _ -> null }
            reconnect()
            assertEquals(listOf("Standup 2026-10-14T09:30", "Retro 2026-10-21T09:30"), shown())
        }

    @Test
    fun aSplitOfASeriesThatIsGoneMakesNothing() =
        runTest {
            offline(GUESTS)
            split()
            server.removeEvent("s")

            reconnect()

            assertEquals(emptyMap(), server.events)
            assertEquals(0, alex.calls(SET), "no guest hears of it")
            assertEquals(emptyList(), shown())
        }

    @Test
    fun aSplitAfterTheSeriesWasEndedElsewhereMakesNothing() =
        runTest {
            offline(GUESTS)
            split()
            server.putEvent(stored("Standup", extra = arrayOf(rule("weekly", "count" to number(1)), GUESTS)), "s")

            reconnect()

            assertEquals(setOf("s"), server.events.keys)
            assertEquals(0, alex.calls(SET), "no guest hears of it")
        }

    @Test
    fun aDateCancelledBetweenReadingAndMakingStaysCancelled() =
        runTest {
            offline()
            split()
            alex.offline = false
            var cancels = true
            alex.beforeAnswer = { methods ->
                if (SET in methods && cancels) {
                    cancels = false
                    server.changeDate("s", THIRD, cancelled)
                }
            }

            assertEquals(true, events.calendars.sendWaiting(), "it is looked at again")
            assertEquals(setOf("s"), server.events.keys)
            reconnect()

            assertEquals(listOf("Standup 2026-10-14T09:30", "Retro 2026-10-21T09:30"), shown())
        }

    @Test
    fun aSplitIntoAnotherLoginWaitsForBothServers() =
        runTest {
            offline()
            split { it.copy(calendar = NINA_HOME) }
            server.changeDate("s", THIRD, cancelled)

            events.calendars.sendWaiting()
            assertEquals(emptyMap(), nina.events, "Alex's server cannot say what the series is")
            reconnect()

            assertEquals(mapOf<String, JsonElement>(THIRD to cancelled), dates(nina.events.values.single()))
            assertEquals(2, repository.listed().size)
        }

    @Test
    fun aSplitOutlivesTheAppClosing() =
        runTest {
            offline()
            split()
            server.changeDate("s", THIRD, cancelled)
            alex.offline = false

            repository = with(events) { synced() }

            assertEquals(listOf("Standup 2026-10-14T09:30", "Retro 2026-10-21T09:30"), shown())
        }

    @Test
    fun deletingTheFutureTakesADateThatWasChangedElsewhere() =
        runTest {
            offline()
            repository.delete(repository.listed()[1].key, SeriesScope.Following).send()
            server.changeDate("s", THIRD, later)

            reconnect()

            assertEquals(listOf("Standup 2026-10-14T09:30"), shown())
        }

    @Test
    fun deletingTheFutureBringsNothingBackThatEndedEarlier() =
        runTest {
            offline()
            repository.delete(repository.listed()[2].key, SeriesScope.Following).send()
            server.putEvent(stored("Standup", extra = arrayOf(rule("weekly", "count" to number(1)))), "s")

            reconnect()

            assertEquals(listOf("Standup 2026-10-14T09:30"), shown())
        }

    private companion object {
        const val SET = "CalendarEvent/set"
        const val SECOND = "2026-10-21T09:30:00"
        const val THIRD = "2026-10-28T09:30:00"
        const val FOURTH = "2026-11-04T09:30:00"
        val GUESTS = people(organizer("alex@cal.test"), guest("mara@studio.test"))
    }
}
