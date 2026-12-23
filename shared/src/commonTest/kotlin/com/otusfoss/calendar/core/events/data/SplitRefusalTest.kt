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

/** A save that makes an event to replace part of another, where the server keeps the other one. */
class SplitRefusalTest {
    private val events = EventsDevice(TestDevice(ALEX, NINA))
    private val server = events.server

    private fun weekly() {
        val people = people(organizer("alex@cal.test"), guest("mara@studio.test"))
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
            renameFromTheSecondWeek(repository)

            with(events) { started() }
            keepTheSeries()
            events.device.alex.offline = false
            events.calendars.sendWaiting()

            assertEquals(setOf("s"), server.events.keys)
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
