package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.NINA_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.patch
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A change the server refuses with nobody waiting for it is still told, once. */
class LateRefusalTest {
    private val device = TestDevice(ALEX, NINA)
    private val server = device.alex.accounts.getValue("a")

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    /** Everything the app was told while the test ran. */
    private fun TestScope.told(calendars: DeviceCalendars): List<RefusedChange> {
        val told = mutableListOf<RefusedChange>()
        backgroundScope.launch { calendars.refusals.collect { told += it } }
        testScheduler.runCurrent()
        return told
    }

    @Test
    fun aRefusalDuringASyncIsTold() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.offline = true
            calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }
            device.alex.offline = false
            device.alex.setError = { _, _ -> "forbidden" }

            calendars.sync.refresh()

            assertEquals(listOf(RefusedChange.SaveEvent), told(calendars))
            assertEquals(emptyList(), told(calendars), "and only once")
        }

    @Test
    fun aRefusalTheCallerHearsIsNotToldAgain() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.setError = { _, _ -> "forbidden" }

            val saved = calendars.events.save { delete(alexEvent(lunch)) }
            val held = calendars.events.hold { patch(alexEvent(lunch), titled("Dinner")) }.send()

            assertEquals(listOf(ChangeResult.Refused, ChangeResult.Refused), listOf(saved, held))
            assertEquals(emptyList(), told(calendars))
        }

    @Test
    fun aRefusalIsKeptForTheNextStart() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            calendars.events.save { create(ALEX_HOME, event("Lunch")) }
            device.alex.offline = false
            device.alex.setError = { _, _ -> "forbidden" }
            calendars.sendWaiting()

            val restarted = start(device)
            restarted.copy.read()

            assertEquals(listOf(RefusedChange.SaveEvent), restarted.refusals.first())
        }

    @Test
    fun removingTheLoginOfAMoveTellsThatTheEventWasNotMoved() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.nina.offline = true
            calendars.events.save { move(alexEvent(lunch), NINA_HOME) }

            calendars.removing(NINA.id)
            calendars.removed(NINA.id)

            assertEquals(listOf(RefusedChange.SaveEvent), told(calendars))
        }
}
