package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.Gate
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChangeQueueInterruptionTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private fun DeviceCalendars.title(key: EventKey) =
        events.events.value
            ?.get(key)
            ?.json
            ?.title()

    @Test
    fun aCreateWhoseAnswerWasLostIsNotMadeTwice() =
        runTest {
            val calendars = synced()
            device.alex.losesAnswer = { "CalendarEvent/set" in it }
            lateinit var key: EventKey

            assertEquals(ChangeResult.Waiting, calendars.events.save { key = create(ALEX_HOME, event("Lunch")) })

            // The app closed here; the next run of it finds the event by its uid.
            device.alex.losesAnswer = { false }
            val restarted = start(device)
            restarted.sync.refresh()

            assertEquals(listOf("Lunch"), server.titles())
            assertEquals("Lunch", restarted.title(key))
            assertEquals(1, checkNotNull(restarted.events.events.value).size)
            assertEquals(1, device.alex.calls("CalendarEvent/set"))
        }

    @Test
    fun aPatchWhoseAnswerWasLostGoesOutAgain() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.losesAnswer = { "CalendarEvent/set" in it }
            assertEquals(ChangeResult.Waiting, calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) })

            device.alex.losesAnswer = { false }
            calendars.sync.refresh()

            assertEquals(listOf("Dinner"), server.titles())
            assertEquals(false, calendars.sendWaiting())
        }

    @Test
    fun aChangeMadeWhileASyncRunsIsKept() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            server.putEvent(event("Brunch", uid = "uid-Lunch"), lunch)
            val gate = Gate(device.alex, "CalendarEvent/changes")
            val refresh = launch { calendars.sync.refresh() }
            gate.awaitRequest()

            val saved = async { calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) } }
            calendars.events.event(alexEvent(lunch)).first { it?.title == "Dinner" }
            gate.open()
            refresh.join()

            assertEquals(ChangeResult.Saved, saved.await())
            assertEquals("Dinner", calendars.title(alexEvent(lunch)))
            assertEquals(listOf("Dinner"), server.titles())
        }

    @Test
    fun aHeldChangeShowsButStaysOnTheDevice() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()

            val held = calendars.events.hold { delete(alexEvent(lunch)) }
            calendars.sync.refresh()

            assertNull(calendars.title(alexEvent(lunch)))
            assertEquals(listOf("Lunch"), server.titles())
            assertEquals(ChangeResult.Saved, held.send())
            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun aHeldChangeCanBeTakenBack() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            val held = calendars.events.hold { delete(alexEvent(lunch)) }

            held.undo()
            calendars.sync.refresh()

            assertEquals("Lunch", calendars.title(alexEvent(lunch)))
            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun aHeldChangeGoesOutAtTheNextStart() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            synced().events.hold { delete(alexEvent(lunch)) }

            start(device).sync.refresh()

            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun aLaterChangeOfTheSameEventWaitsBehindTheHeldOne() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            val held = calendars.events.hold { patch(alexEvent(lunch), titled("Dinner")) }

            assertEquals(ChangeResult.Waiting, calendars.events.save { patch(alexEvent(lunch), titled("Supper")) })
            assertEquals("Supper", calendars.title(alexEvent(lunch)))
            held.send()

            assertEquals(listOf("Supper"), server.titles())
        }

    @Test
    fun takingBackAHeldCreateTakesBackWhatWasAddedOnTop() =
        runTest {
            val calendars = synced()
            lateinit var key: EventKey
            val held = calendars.events.hold { key = create(ALEX_HOME, event("Lunch")) }
            calendars.events.save { patch(key, titled("Dinner")) }

            held.undo()

            assertNull(calendars.title(key))
            assertEquals(false, calendars.sendWaiting())
            assertEquals(emptyList(), server.titles())
        }

    /** Saves a new event, and gives its key with the id the server knows it by. */
    private suspend fun DeviceCalendars.made(title: String): Pair<EventKey, String> {
        lateinit var key: EventKey
        events.save { key = create(ALEX_HOME, event(title)) }
        return key to server.events.keys.last()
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
            val restarted = start(device).also { it.sync.refresh() }
            assertNull(restarted.title(lunch))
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
    fun anEditSavedWhileTheCheckRunsStillReachesItsEvent() =
        runTest {
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            val json = server.events.getValue(id)
            // The server says the event is gone, and has it again a moment later.
            server.events.remove(id)
            server.putEvent(event("Walk"))
            lateinit var held: HeldChange
            device.alex.beforeAnswer = {
                if (it == listOf("CalendarEvent/get")) held = calendars.events.hold { patch(lunch, titled("Dinner")) }
            }
            calendars.sync.refresh()

            device.alex.beforeAnswer = {}
            server.events[id] = json

            assertEquals(ChangeResult.Saved, held.send())
            assertEquals("Dinner", calendars.title(lunch))
        }

    @Test
    fun aSyncCutBeforeTheServerSaidWhatIsGoneDeletesNothing() =
        runTest {
            val calendars = synced()
            val (lunch, id) = calendars.made("Lunch")
            server.removeEvent(id)
            device.alex.losesAnswer = { it == listOf("CalendarEvent/get") }

            calendars.sync.refresh()

            assertEquals("Lunch", calendars.title(lunch))
            device.alex.losesAnswer = { false }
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

            calendars.sync.refresh()

            assertEquals("Dinner", calendars.title(lunch))
            assertEquals("Walk", calendars.title(walk))
            held.send()
            assertNull(calendars.title(lunch))
        }
}
