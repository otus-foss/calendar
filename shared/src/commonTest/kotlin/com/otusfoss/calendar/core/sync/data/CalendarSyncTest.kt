package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.rights
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarSyncTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    private fun DeviceCalendars.titles(): Map<EventKey, String> =
        events.events.value
            .orEmpty()
            .mapValues { it.value.json.title() }

    @Test
    fun theFirstSyncShowsEveryEvent() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)

            calendars.sync.refresh()

            assertEquals(mapOf(alexEvent(lunch) to "Lunch"), calendars.titles())
            assertTrue(calendars.sync.status.value.loaded)
            assertNull(calendars.sync.status.value.problem)
        }

    @Test
    fun aLaterSyncFetchesOnlyWhatChanged() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val dinner = server.putEvent(event("Dinner"))
            val calendars = start(device)
            calendars.sync.refresh()
            val queries = device.alex.calls("CalendarEvent/query")

            server.putEvent(event("Brunch", uid = "uid-Lunch"), lunch)
            server.removeEvent(dinner)
            val walk = server.putEvent(event("Walk"))
            calendars.sync.refresh()

            assertEquals(mapOf(alexEvent(lunch) to "Brunch", alexEvent(walk) to "Walk"), calendars.titles())
            assertEquals(queries, device.alex.calls("CalendarEvent/query"), "only the first sync reads all ids")
        }

    @Test
    fun changesThatComeInPagesAreAllApplied() =
        runTest {
            val calendars = start(device)
            calendars.sync.refresh()
            device.alex.objectLimit = 2
            val restarted = start(device)
            (1..5).forEach { server.putEvent(event("Event $it")) }

            restarted.sync.refresh()

            assertEquals(5, restarted.titles().size)
            assertEquals(3, device.alex.calls("CalendarEvent/changes"))
        }

    @Test
    fun aFullReadPagesThroughEveryIdWithinTheServersLimits() =
        runTest {
            device.alex.queryLimit = 4
            device.alex.objectLimit = 3
            (1..11).forEach { server.putEvent(event("Event $it")) }
            val calendars = start(device)

            calendars.sync.refresh()

            assertEquals(11, calendars.titles().size)
            assertNull(calendars.sync.status.value.problem)
        }

    @Test
    fun eventsTooLargeForOneAnswerAreReadInParts() =
        runTest {
            val large = "description" to JsonPrimitive("x".repeat(LARGE))
            val calendars = start(device)

            (1..4).forEach { server.putEvent(JsonObject(event("Event $it") + large)) }
            calendars.sync.refresh()
            assertEquals(4, calendars.titles().size)

            (5..8).forEach { server.putEvent(JsonObject(event("Event $it") + large)) }
            calendars.sync.refresh()
            assertEquals(8, calendars.titles().size)
            assertNull(calendars.sync.status.value.problem)
        }

    @Test
    fun aListOfChangesThatNeverEndsIsReadInFullInstead() =
        runTest {
            val ids = (1..2).map { server.putEvent(event("Event $it")) }
            start(device).sync.refresh()
            device.alex.objectLimit = 1
            val restarted = start(device)
            device.alex.beforeAnswer = { names ->
                if ("CalendarEvent/changes" in names) ids.forEach { server.putEvent(event("Changed $it"), it) }
            }

            restarted.sync.refresh()

            assertEquals(2, restarted.titles().size)
            assertNull(restarted.sync.status.value.problem)
        }

    @Test
    fun aListOfIdsThatNeverEndsLeavesTheOtherLoginsAlone() =
        runTest {
            val device = TestDevice(ALEX, NINA)
            device.nina.accounts
                .getValue("a")
                .putEvent(event("Run"))
            var made = 0
            device.alex.beforeAnswer = { names ->
                val events =
                    device.alex.accounts
                        .getValue("a")
                        .events
                if ("CalendarEvent/query" in names) events["x${++made}"] = event("Bait")
            }
            val calendars = start(device)

            calendars.sync.refresh()

            assertEquals(listOf("Run"), calendars.titles().values.toList())
            assertEquals(SyncProblem.Server, calendars.sync.status.value.problem)
        }

    @Test
    fun aStateTheServerForgotIsReadInFull() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val dinner = server.putEvent(event("Dinner"))
            val calendars = start(device)
            calendars.sync.refresh()

            server.removeEvent(lunch)
            server.forgotten = server.state
            calendars.sync.refresh()

            assertEquals(mapOf(alexEvent(dinner) to "Dinner"), calendars.titles())
            assertNull(calendars.sync.status.value.problem)
        }

    @Test
    fun eventsThatKeepChangingWhilePagingTakeNothingOut() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            server.forgotten = server.state + 1
            server.removeEvent(lunch)
            (1..6).forEach { server.putEvent(event("Event $it")) }
            server.forgotten = server.state
            device.alex.queryLimit = 2
            var more = 0
            device.alex.beforeAnswer = { names ->
                if ("CalendarEvent/query" in names) server.putEvent(event("Late ${++more}"))
            }

            calendars.sync.refresh()

            assertTrue(alexEvent(lunch) in calendars.titles(), "an unsure reading must not delete")
            assertNull(device.cache.value(ALEX.id, "eventState:a"))
        }

    @Test
    fun aServerThatDoesNotPageTakesNothingOut() =
        runTest {
            val events = (1..6).map { server.putEvent(event("Event $it")) }
            val calendars = start(device)
            calendars.sync.refresh()
            server.forgotten = server.state + 1
            device.alex.queryLimit = 2
            device.alex.pages = false

            calendars.sync.refresh()

            assertEquals(events.size, calendars.titles().size)
        }

    @Test
    fun whatTheDeviceKeptShowsWithoutTheServer() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            start(device).sync.refresh()
            device.alex.offline = true

            val restarted = start(device)
            restarted.events.events.first { it != null }

            assertEquals(mapOf(alexEvent(lunch) to "Lunch"), restarted.titles())
            restarted.sync.refresh()
            assertEquals(mapOf(alexEvent(lunch) to "Lunch"), restarted.titles())
            assertEquals(SyncProblem.Offline, restarted.sync.status.value.problem)
            assertTrue(restarted.sync.status.value.loaded)
        }

    @Test
    fun anAccountSharedWithTheUserIsReadBesideTheirOwn() =
        runTest {
            val mine = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            val team = shared.addCalendar("Team")
            val theirs = shared.putEvent(event("Planning", team))
            device.alex.sessionState++

            calendars.sync.refresh()

            val sharedKey = EventKey(AccountKey(ALEX.id, "b"), theirs)
            assertEquals(mapOf(alexEvent(mine) to "Lunch", sharedKey to "Planning"), calendars.titles())

            device.alex.accounts.remove("b")
            device.alex.sessionState++
            calendars.sync.refresh()

            assertEquals(mapOf(alexEvent(mine) to "Lunch"), calendars.titles())
            assertTrue(device.cache.readAll(ALEX.id, CacheKind.Event).size == 1)
        }

    @Test
    fun aCalendarSharedLaterReadsItsAccountInFull() =
        runTest {
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            val open = shared.addCalendar("Open")
            val closed = shared.addCalendar("Closed", properties = arrayOf("myRights" to rights(mayRead = false)))
            shared.putEvent(event("Planning", open))
            val calendars = start(device)
            calendars.sync.refresh()
            val fullReads = device.alex.calls("CalendarEvent/query")

            calendars.sync.refresh()
            assertEquals(fullReads, device.alex.calls("CalendarEvent/query"))

            // Sharing changes no event, so only the calendar's rights tell.
            shared.calendars[closed] =
                JsonObject(shared.calendars.getValue(closed) + ("myRights" to rights(mayRead = true)))
            calendars.sync.refresh()
            assertTrue(device.alex.calls("CalendarEvent/query") > fullReads)
        }

    @Test
    fun severalRefreshesAtOnceShareOneRun() =
        runTest {
            val calendars = start(device)

            (1..5).map { async { calendars.sync.refresh() } }.awaitAll()

            assertTrue(device.alex.calls("Calendar/get") <= 2, "one run, and one for those that asked during it")
        }

    @Test
    fun tenThousandEventsAreReadAndKeptAsTheyAre() =
        runTest {
            (1..MANY).forEach { server.putEvent(event("Event $it")) }
            val calendars = start(device)

            calendars.sync.refresh()

            val shown = checkNotNull(calendars.events.events.value)
            assertEquals(MANY, shown.size)
            calendars.sync.refresh()
            assertTrue(shown === calendars.events.events.value, "nothing changed, so nothing is rebuilt")
        }

    private companion object {
        const val MANY = 10_000

        /** Four events of this size do not fit into one answer. */
        const val LARGE = 5 * 1024 * 1024
    }
}
