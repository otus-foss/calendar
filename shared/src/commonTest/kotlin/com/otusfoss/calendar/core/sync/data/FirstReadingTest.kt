package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The first sync shows its events as they come, and never takes one that has not come yet for deleted. */
class FirstReadingTest : FirstReadingSetup() {
    @Test
    fun theWeeksAroundTodayShowTogetherBeforeTheRest() =
        runTest {
            putOldAndNear()
            val calendars = app()
            val shown = mutableListOf<List<String>>()
            device.alex.beforeAnswer = { calendars.titles().takeIf { it.isNotEmpty() }?.let(shown::add) }

            calendars.sync.refresh()

            assertTrue(shown.first().containsAll(listOf("Near -1", "Near 1", "Near 35")), "${shown.first()}")
            assertTrue(shown.first().size < server.events.size)
            assertMatchesServer(calendars)
        }

    @Test
    fun whatFollowsTheEventsRunsAFewTimesOnly() =
        runTest {
            repeat(30 * BATCH) { server.putEvent(dated("Old $it", inDays = -365)) }
            val calendars = app()
            val sizes = mutableSetOf<Int>()
            device.alex.beforeAnswer = { sizes += calendars.titles().size }

            calendars.sync.refresh()

            assertEquals(setOf(0, 3, 6, 12, 24, 48), sizes)
            assertMatchesServer(calendars)
        }

    @Test
    fun aSmallCalendarTakesFourRequests() =
        runTest {
            device.alex.objectLimit = 500
            putOldAndNear()

            app().sync.refresh()

            assertEquals(4, device.alex.requests.size)
        }

    @Test
    fun whatCameBeforeTheConnectionWasLostIsNotFetchedAgain() =
        runTest {
            putOldAndNear()
            val calendars = app()
            cutAfter(allowed = 6)
            calendars.sync.refresh()
            val kept = calendars.titles().size
            assertTrue(kept in 1 until server.events.size)
            assertEquals(keptIds().size, kept, "what was saved shows")
            assertNull(eventState(), "a part is never kept as the whole")
            reconnect()
            val before = device.alex.requests.size

            // The app was stopped meanwhile.
            val restarted = app()
            restarted.sync.refresh()

            val fetched =
                device.alex.requests
                    .drop(before)
                    .count { it == listOf("CalendarEvent/get") }
            assertEquals((server.events.size - kept + BATCH - 1) / BATCH, fetched)
            assertMatchesServer(restarted)
        }

    @Test
    fun changesOnTheServerDuringTheReadingAreAppliedWithTheNextSync() =
        runTest {
            putOldAndNear()
            val calendars = app()
            val (deleted, edited) = server.events.keys.toList()
            var changed = false
            device.alex.beforeAnswer = {
                if (!changed && calendars.titles().size > 2 * BATCH) {
                    changed = true
                    server.removeEvent(deleted)
                    server.putEvent(dated("Edited", inDays = 2), edited)
                    server.putEvent(dated("New", inDays = 3))
                }
            }

            calendars.sync.refresh()
            calendars.sync.refresh()

            assertTrue(changed)
            assertMatchesServer(calendars)
        }

    @Test
    fun changesWhileTheReadingWasStoppedAreApplied() =
        runTest {
            putOldAndNear()
            cutAfter(allowed = 5)
            val calendars = app()
            calendars.sync.refresh()
            reconnect()
            val here =
                calendars.events.events.value
                    .orEmpty()
                    .keys
                    .filter { it.account == ALEX_ACCOUNT }
                    .map { it.id }
            val missing = server.events.keys - here.toSet()
            server.removeEvent(here[0])
            server.putEvent(dated("Edited", inDays = 2), here[1])
            server.removeEvent(missing.first())
            server.putEvent(dated("Edited too", inDays = 2), missing.last())
            server.putEvent(dated("New", inDays = 3))

            val restarted = app()
            restarted.sync.refresh()

            assertMatchesServer(restarted)
        }

    @Test
    fun anEventMadeAndDeletedDuringTheReadingDoesNotStay() =
        runTest {
            putOldAndNear()
            var short: String? = null
            device.alex.beforeAnswer = { names ->
                // Made between the pages of ids, so that it is listed, and gone before the changes are read.
                val lists = "CalendarEvent/query" in names
                if (lists && short == null && device.alex.calls("CalendarEvent/query") > 0) {
                    short = server.putEvent(dated("Short", inDays = 1))
                }
                if ("CalendarEvent/changes" in names) short?.takeIf { it in server.events }?.let(server::removeEvent)
            }
            device.alex.queryLimit = 5
            val calendars = app()

            calendars.sync.refresh()

            assertNotNull(short)
            assertMatchesServer(calendars)
        }
}
