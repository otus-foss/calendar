package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.NINA_HOME
import com.otusfoss.calendar.testing.TestDevice
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private val WRITES = setOf("create", "update", "destroy")

/** A save that makes an event to replace part of another, where the server keeps the other one. */
class SplitRefusalTest {
    private val events = EventsDevice(TestDevice(ALEX, NINA))
    private val server = events.server

    private fun weekly() {
        val people = people(organizer("alex@cal.test"), guest("ruby@studio.test"))
        server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), people)), "s")
    }

    private suspend fun TestScope.renameFromTheSecondWeek(repository: StoredEventRepository): ChangeResult =
        repository.edit(repository.listed()[1], SeriesScope.Following) { it.copy(title = "Retro") }

    private fun keepTheSeries() {
        events.device.alex.setError = { _, id -> "forbidden".takeIf { id == "s" } }
    }

    @Test
    fun aSplitWhoseSeriesCannotBeEndedTakesTheNewSeriesBack() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            val sets = events.recordSets()
            keepTheSeries()

            val result = renameFromTheSecondWeek(repository)

            assertEquals(ChangeResult.Refused, result)
            assertEquals(setOf("s"), server.events.keys)
            assertEquals(listOf("Standup", "Standup", "Standup"), repository.listed().map { it.title })
            // The guests heard of the new series, so they hear that it is off.
            assertEquals(true, sets.single { "destroy" in it }.telling())
        }

    @Test
    fun theNewSeriesIsTakenBackAlsoAfterTheAppClosed() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            events.device.alex.offline = true
            assertEquals(ChangeResult.Waiting, renameFromTheSecondWeek(repository))

            with(events) { started() }
            val sets = events.recordSets()
            keepTheSeries()
            events.device.alex.offline = false

            assertFalse(events.calendars.sendWaiting())
            assertFalse(events.calendars.hasWaiting)
            // The new series is made, the old one refuses to end, and the new one is taken back.
            assertEquals(listOf("create", "update", "destroy"), sets.map { set -> set.keys.first { it in WRITES } })
            assertEquals(true, sets.last().telling())
            assertEquals(setOf("s"), server.events.keys)
        }

    @Test
    fun aLaterEditKeepsTheNewSeriesWhenTheOldOneCannotBeEnded() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            events.device.alex.methodError = { method, arguments ->
                "serverFail".takeIf { method == "CalendarEvent/set" && "s" in arguments["update"].toString() }
            }
            renameFromTheSecondWeek(repository)

            repository.edit(repository.titled("Retro")) { it.copy(title = "Demo") }
            repeat(3) { events.calendars.sendWaiting() }

            assertEquals(false, events.calendars.hasWaiting)
            assertEquals(true, "Demo" in server.titles())
        }

    @Test
    fun aRefusedSplitTakesAlongAMoveMadeOfTheCutSeries() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            events.device.alex.offline = true
            renameFromTheSecondWeek(repository)
            repository.edit(repository.titled("Standup")) { it.copy(time = hour(14, hour = 14)) }

            events.device.alex.setError = { _, id -> "forbidden".takeIf { id == "new" } }
            events.device.alex.offline = false
            events.calendars.sendWaiting()

            assertEquals(false, "until" in server.events.getValue("s")["recurrenceRule"].toString())
        }

    @Test
    fun aMoveDoesNotTakeAnOlderCopyForItsOwn() =
        runTest {
            server.putEvent(stored("Lunch"), "s")
            val repository = with(events) { synced() }
            val nina = events.device.nina
            nina.accounts.getValue("a").putEvent(stored("Lunch", extra = arrayOf("title" to text("Old copy"))))
            nina.losesAnswer = { "CalendarEvent/set" in it }

            repository.edit(repository.listed().single()) { it.copy(calendar = NINA_HOME) }
            nina.losesAnswer = { false }
            events.calendars.sync.refresh()

            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun aMoveThatCannotDeleteTheOriginalLeavesNoCopy() =
        runTest {
            server.putEvent(stored("Lunch"), "s")
            val repository = with(events) { synced() }
            keepTheSeries()

            val result = repository.edit(repository.listed().single()) { it.copy(calendar = NINA_HOME) }

            assertEquals(ChangeResult.Refused, result)
            assertEquals(setOf("s"), server.events.keys)
            assertEquals(
                emptySet(),
                events.device.nina.accounts
                    .getValue("a")
                    .events.keys,
            )
            assertEquals(listOf("Lunch"), repository.listed().map { it.title })
        }
}
