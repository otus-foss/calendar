package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CachedObject
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.rights
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a server or a device cannot do costs time during the first sync, but no event. */
class FirstReadingFailuresTest : FirstReadingSetup() {
    @Test
    fun aServerThatForgotTheStateIsReadInFull() =
        runTest {
            putOldAndNear()
            cutAfter(allowed = 5)
            val calendars = app()
            calendars.sync.refresh()
            reconnect()
            server.removeEvent(
                calendars.events.events.value
                    .orEmpty()
                    .keys
                    .first()
                    .id,
            )
            server.putEvent(dated("New", inDays = 3))
            server.forgotten = server.state

            calendars.sync.refresh()

            assertMatchesServer(calendars)
        }

    @Test
    fun changesTooLargeForOneAnswerAreReadInParts() =
        runTest {
            putOldAndNear()
            cutAfter(allowed = 5)
            val calendars = app()
            calendars.sync.refresh()
            reconnect()
            val large = "description" to JsonPrimitive("x".repeat(LARGE))
            repeat(BATCH) { server.putEvent(JsonObject(dated("Large $it", inDays = 2) + large)) }

            calendars.sync.refresh()

            assertMatchesServer(calendars)
        }

    @Test
    fun aServerThatCannotFilterByDateShowsEverythingAtTheEnd() =
        runTest {
            putOldAndNear()
            device.alex.methodError = { method, arguments ->
                val dated = (arguments["filter"] as? JsonObject)?.contains("after") == true
                "unsupportedFilter".takeIf { method == "CalendarEvent/query" && dated }
            }
            val calendars = app()
            cutAfter(allowed = 6)
            calendars.sync.refresh()
            assertEquals(emptyList(), calendars.titles(), "a reminder could be missed in between")
            reconnect()

            calendars.sync.refresh()

            assertMatchesServer(calendars)
        }

    @Test
    fun eventsTheDeviceCouldNotSaveInBetweenAreSavedAtTheEnd() =
        runTest {
            putOldAndNear()
            val calendars = app()
            device.alex.beforeAnswer = { cache.locked = calendars.titles().size in 1..2 * BATCH }

            calendars.sync.refresh()

            assertMatchesServer(calendars)
            assertEquals(server.titles().sorted(), app().also { it.copy.read() }.titles())
        }

    @Test
    fun changesTheDeviceCouldNotSaveAreAskedForAgain() =
        runTest {
            putOldAndNear()
            val calendars = app()
            calendars.sync.refresh()
            server.events.keys
                .toList()
                .take(2 * BATCH)
                .forEach { server.putEvent(dated("Edited $it", inDays = 2), it) }
            var pages = 0
            device.alex.beforeAnswer = { if ("CalendarEvent/changes" in it) cache.locked = ++pages == 1 }
            calendars.sync.refresh()
            assertTrue(pages > 1)

            val restarted = app()
            restarted.sync.refresh()

            assertMatchesServer(restarted)
        }

    @Test
    fun aLoginThatStoppedLeavesTheOtherOneWhole() =
        runTest {
            putOldAndNear()
            val nina = device.nina.accounts.getValue("a")
            repeat(7) { nina.putEvent(dated("Nina $it", inDays = it)) }
            cutAfter(allowed = 5)

            val calendars = app()
            calendars.sync.refresh()

            assertNull(eventState())
            assertEquals("s${nina.state}", cache.value(NINA.id, eventStateName("a")))
            reconnect()
            calendars.sync.refresh()
            assertMatchesServer(calendars)
        }

    @Test
    fun aRowThatNoLongerOpensAmongAPartIsReadAgain() =
        runTest {
            putOldAndNear()
            cutAfter(allowed = 5)
            app().sync.refresh()
            reconnect()
            cache.write(ALEX.id) { put(CacheKind.Event, CachedObject("a", idOf("Near 1"), "broken")) }

            val restarted = app()
            restarted.sync.refresh()

            assertMatchesServer(restarted)
        }

    @Test
    fun aCalendarSharedDuringAReadingThatStoppedIsReadToo() =
        runTest {
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            val open = shared.addCalendar("Open")
            val closed = shared.addCalendar("Closed", properties = arrayOf("myRights" to rights(mayRead = false)))
            repeat(9) { shared.putEvent(dated("Open $it", inDays = -365, open)) }
            cutAfter(allowed = 6)
            val calendars = app()
            calendars.sync.refresh()
            val key = AccountKey(ALEX.id, "b")
            assertTrue(
                calendars.copy
                    .read()
                    .serverIds(key)
                    .size in 1..8,
            )
            reconnect()
            shared.calendars[closed] =
                JsonObject(shared.calendars.getValue(closed) + ("myRights" to rights(mayRead = true)))
            // The server lists what the user may read, and no change of an event tells of it.
            shared.putEvent(event("Closed", closed))

            calendars.sync.refresh()

            assertEquals(shared.events.keys, calendars.copy.read().serverIds(key))
            assertEquals("s${shared.state}", cache.value(ALEX.id, eventStateName("b")))
        }

    private companion object {
        /** Three events of this size do not fit into one answer. */
        const val LARGE = 6 * 1024 * 1024
    }
}
