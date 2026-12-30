package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Events made here whose deletion `/changes` may leave out. */
class GoneEventTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private fun DeviceCalendars.title(key: EventKey) =
        events.events.value
            ?.get(key)
            ?.json
            ?.title()

    /** Saves a new event, and gives its key with the id the server knows it by. */
    private suspend fun DeviceCalendars.made(title: String): Pair<EventKey, String> {
        lateinit var key: EventKey
        events.save { key = create(ALEX_HOME, event(title)) }
        return key to server.events.keys.last()
    }

    /** Only a full read asks for the event ids. */
    private fun idQueries() = device.alex.calls("CalendarEvent/query")

    /** How many id queries [syncs] syncs make, each after something changed at the server. */
    private suspend fun DeviceCalendars.queriesOfChangedSyncs(syncs: Int = 3): Int {
        val before = idQueries()
        repeat(syncs) {
            server.putEvent(event("Other $it"))
            sync.refresh()
        }
        return idQueries() - before
    }

    @Test
    fun anEventMadeHereAndDeletedElsewhereBeforeTheNextSyncGoes() =
        runTest {
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            server.removeEvent(id)
            val walk = server.putEvent(event("Walk"))

            calendars.sync.refresh()

            assertNull(calendars.title(lunch))
            assertEquals("Walk", calendars.title(alexEvent(walk)))
            assertEquals(0, calendars.queriesOfChangedSyncs())
            assertNull(start(device).also { it.sync.refresh() }.title(lunch))
        }

    @Test
    fun anEventTheServerWronglyDoesNotFindByIdStaysAndIsReadInFullForOnce() =
        runTest {
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            calendars.sync.refresh()
            server.denies = { asked, idOnly -> idOnly && asked == id }
            server.putEvent(event("Walk"))
            val before = idQueries()

            calendars.sync.refresh()

            assertEquals("Lunch", calendars.title(lunch))
            assertEquals(2, idQueries() - before)
            assertEquals(0, calendars.queriesOfChangedSyncs())
            val restarted = start(device)
            assertEquals(0, restarted.queriesOfChangedSyncs())
            assertEquals("Lunch", restarted.title(lunch))
        }

    @Test
    fun anEventAFullReadDoesNotGetGoesAndIsNotReadForAgain() =
        runTest {
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            val (walk, gone) = calendars.made("Walk")
            server.denies = { asked, idOnly -> !idOnly && asked == id }
            server.removeEvent(gone)

            calendars.sync.refresh()

            assertNull(calendars.title(walk))
            assertNull(calendars.title(lunch))
            assertEquals(0, calendars.queriesOfChangedSyncs())
        }

    @Test
    fun nothingIsReadInFullWhileNothingIsMissing() =
        runTest {
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            assertEquals(0, calendars.queriesOfChangedSyncs())

            // The server lists this deletion, since the device knew the event.
            server.removeEvent(id)
            assertEquals(0, calendars.queriesOfChangedSyncs())
            assertNull(calendars.title(lunch))
        }

    @Test
    fun aFullReadCutAtAnyRequestDeletesNothing() =
        runTest {
            val older = server.putEvent(event("Older"))
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            server.removeEvent(id)

            // After the request for changes: the check, two pages of ids, and the events.
            for (cut in 2..5) {
                var request = 0
                // Every answer from there on is lost, so the client's second try is too.
                device.alex.losesAnswer = { ++request >= cut }
                calendars.sync.refresh()

                assertTrue(request >= cut)
                assertEquals("Lunch", calendars.title(lunch))
                assertEquals("Older", calendars.title(alexEvent(older)))
            }

            device.alex.losesAnswer = { false }
            calendars.sync.refresh()
            assertNull(calendars.title(lunch))
            assertEquals("Older", calendars.title(alexEvent(older)))
        }

    @Test
    fun anEventDeletedWhileItsChangeIsReadGoesAtTheNextSync() =
        runTest {
            val calendars = synced()
            calendars.made("Walk")
            calendars.sync.refresh()
            val (lunch, id) = calendars.made("Lunch")
            device.alex.beforeAnswer = {
                if (it == listOf("CalendarEvent/get") && id in server.events) server.removeEvent(id)
            }
            calendars.sync.refresh()

            device.alex.beforeAnswer = {}
            calendars.sync.refresh()

            assertNull(calendars.title(lunch))
        }

    @Test
    fun whatWaitsToBeSentStays() =
        runTest {
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            val held = calendars.events.hold { patch(lunch, titled("Dinner")) }
            lateinit var walk: EventKey
            calendars.events.hold { walk = create(ALEX_HOME, event("Walk")) }
            server.removeEvent(id)
            val before = idQueries()

            calendars.sync.refresh()

            assertEquals("Dinner", calendars.title(lunch))
            assertEquals("Walk", calendars.title(walk))
            assertEquals(before, idQueries())
            held.send()
            assertNull(calendars.title(lunch))
        }

    @Test
    fun anIdWhoseEventTheDeviceNoLongerHasIsNotAskedFor() =
        runTest {
            val calendars = synced()
            val (_, id) = calendars.made("Lunch")
            calendars.sync.refresh()
            server.removeEvent(id)
            device.cache.forget(ALEX.id)

            val restarted = start(device).also { it.sync.refresh() }

            assertEquals(0, restarted.queriesOfChangedSyncs())
        }
}
