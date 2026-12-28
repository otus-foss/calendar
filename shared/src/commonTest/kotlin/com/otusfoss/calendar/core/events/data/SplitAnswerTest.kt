package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * "This and future events" makes a series and then ends the old one. Here the answer to the second
 * part never comes. The third week has a title of its own, the only one, so the server refuses the
 * same patch once it took it.
 */
class SplitAnswerTest {
    private val events = EventsDevice()
    private val alex = events.device.alex
    private val server = events.server
    private lateinit var repository: StoredEventRepository

    @BeforeTest
    fun series() {
        val people = people(organizer("alex@cal.test"), guest("ruby@studio.test"))
        val named = JsonObject(mapOf("2026-10-28T09:30:00" to JsonObject(mapOf("title" to text("Review")))))
        val extra = arrayOf(rule("weekly"), people, "recurrenceOverrides" to named)
        server.putEvent(stored("Standup", extra = extra), "s")
    }

    private suspend fun TestScope.renameFromTheSecondWeek(): ChangeResult {
        repository = with(events) { synced() }
        return repository.edit(repository.listed()[1], SeriesScope.Following) { it.copy(title = "Retro") }
    }

    /** Fails the request that ends the old series: after the server did it, or before. */
    private fun loseTheEnd(done: Boolean) {
        var sets = 0
        alex.beforeAnswer = { methods ->
            if (SET in methods) sets++
            if (SET in methods && sets == 2 && !done) throw IOException("The request was lost")
        }
        alex.losesAnswer = { SET in it && sets == 2 && done }
    }

    private suspend fun assertSplit() {
        assertEquals(listOf("Standup", "Retro", "Retro"), repository.listed().map { it.title })
        assertEquals(2, server.events.size)
        assertEquals("2026-10-14T09:30:00", ended())
    }

    private fun ended() =
        server.events["s"]
            ?.get("recurrenceRule")
            ?.jsonObject
            ?.string("until")

    @Test
    fun aSplitTheServerTookStays() =
        runTest {
            loseTheEnd(done = true)
            assertEquals(ChangeResult.Waiting, renameFromTheSecondWeek())
            val sets = events.recordSets()

            events.calendars.sync.refresh()

            assertEquals(emptyList(), sets, "nothing is sent again, and nothing is taken back")
            assertEquals(false, events.calendars.sendWaiting())
            assertSplit()
        }

    @Test
    fun aSplitTheServerNeverGotIsFinished() =
        runTest {
            loseTheEnd(done = false)
            assertEquals(ChangeResult.Waiting, renameFromTheSecondWeek())
            assertEquals(null, ended())

            events.calendars.sync.refresh()

            assertEquals(false, events.calendars.sendWaiting())
            assertSplit()
        }

    @Test
    fun aSplitIsFinishedAfterAnotherDeviceTookTheLastTitleOff() =
        runTest {
            loseTheEnd(done = false)
            renameFromTheSecondWeek()
            server.putEvent(JsonObject(server.events.getValue("s") - "recurrenceOverrides"), "s")

            events.calendars.sync.refresh()

            assertSplit()
        }

    @Test
    fun aSplitTheServerTookStaysAlsoAfterTheAppClosed() =
        runTest {
            loseTheEnd(done = true)
            renameFromTheSecondWeek()

            repository = with(events) { synced() }

            assertSplit()
        }

    @Test
    fun aSplitStaysAfterTheOldSeriesWasChangedElsewhere() =
        runTest {
            loseTheEnd(done = true)
            renameFromTheSecondWeek()
            server.putEvent(JsonObject(server.events.getValue("s") + rule("weekly", "count" to number(1))), "s")

            events.calendars.sync.refresh()

            assertEquals(2, server.events.size)
            assertEquals(null, ended(), "what the other device wrote stays")
        }

    @Test
    fun aSplitStaysAfterAnotherDeviceLinkedTheOldSeries() =
        runTest {
            loseTheEnd(done = true)
            renameFromTheSecondWeek()
            val old = server.events.getValue("s")
            val links = old.getValue("relatedTo").jsonObject
            val more = JsonObject(links + ("other" to links.values.first()))
            server.putEvent(JsonObject(old + ("relatedTo" to more)), "s")
            val sets = events.recordSets()

            events.calendars.sync.refresh()

            assertEquals(emptyList(), sets)
            assertEquals(
                more.keys,
                server.events
                    .getValue("s")
                    .getValue("relatedTo")
                    .jsonObject.keys,
            )
            assertSplit()
        }

    @Test
    fun theNewSeriesStaysWhenTheOldOneIsGone() =
        runTest {
            loseTheEnd(done = true)
            renameFromTheSecondWeek()
            server.removeEvent("s")

            events.calendars.sync.refresh()

            assertEquals(listOf("Retro"), server.titles())
            assertEquals(false, events.calendars.sendWaiting())
        }

    @Test
    fun aSplitTakenAtTheLastTryStays() =
        runTest {
            var tries = 0
            alex.methodError = { method, arguments ->
                "serverFail".takeIf { method == SET && "update" in arguments && ++tries < TRIES }
            }
            alex.failsAfter = { method, arguments -> method == SET && "update" in arguments && tries == TRIES }
            renameFromTheSecondWeek()

            assertEquals(true, events.calendars.sendWaiting())
            assertEquals(false, events.calendars.sendWaiting(), "the third try is the last one")

            assertSplit()
        }

    @Test
    fun aSplitWaitsWhileNobodyCanSayWhatBecameOfIt() =
        runTest {
            loseTheEnd(done = true)
            renameFromTheSecondWeek()
            alex.methodError = { method, _ -> "forbidden".takeIf { method == "CalendarEvent/get" } }
            repeat(TRIES) { assertEquals(true, events.calendars.sendWaiting()) }

            alex.methodError = { _, _ -> null }
            events.calendars.sync.refresh()

            assertSplit()
        }

    private companion object {
        const val SET = "CalendarEvent/set"
        const val TRIES = 3
    }
}
