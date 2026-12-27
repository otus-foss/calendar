package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.patch
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A send that leaves something behind asks to be run again. */
class SendWakeTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")
    private val lunch = server.putEvent(event("Lunch"))
    private var wakes = 0

    private suspend fun TestScope.synced() = device.start(backgroundScope) { wakes++ }.also { it.sync.refresh() }

    private fun TestScope.restarted() = device.start(backgroundScope) { wakes++ }

    @Test
    fun aChangeThatReachesTheServerAsksForNothing() =
        runTest {
            val calendars = synced()

            calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }

            assertEquals(0, wakes)
            assertFalse(calendars.hasWaiting)
        }

    @Test
    fun aChangeThatWaitsForTheNetworkAsksForALaterRun() =
        runTest {
            val calendars = synced()
            device.alex.offline = true

            calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }

            assertEquals(1, wakes)
            assertTrue(calendars.hasWaiting)
        }

    @Test
    fun aSyncThatCannotSendWhatWaitsAsksAgain() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }
            wakes = 0

            restarted().sync.refresh()

            assertEquals(1, wakes)
        }

    @Test
    fun theBackgroundJobsOwnRunAsksForNoOther() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }
            wakes = 0

            assertTrue(calendars.sendWaiting())

            assertEquals(0, wakes)
        }

    @Test
    fun aHeldChangeWaitsButAsksForNothingYet() =
        runTest {
            val calendars = synced()

            calendars.events.hold { delete(alexEvent(lunch)) }

            assertTrue(calendars.hasWaiting)
            assertEquals(0, wakes)
        }
}
