package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.ImpossibleChange
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** A change the device cannot store is turned down, since the app's next start would not have it. */
class FullDeviceTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private fun DeviceCalendars.titles() =
        events.events.value
            .orEmpty()
            .values
            .mapNotNull { it.title }

    @Test
    fun anOfflineEventThatCouldNotBeStoredIsRefusedAndDoesNotShow() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            device.full = true

            val result = calendars.events.save { create(ALEX_HOME, event("Lunch")) }

            assertEquals(ChangeResult.Refused, result)
            assertEquals(emptyList(), calendars.titles())
        }

    @Test
    fun aDeletionThatCouldNotBeStoredLeavesTheEvent() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.full = true

            val held = calendars.events.hold { delete(alexEvent(lunch)) }

            // Nothing is held, so no toast offers to undo it.
            assertSame(ImpossibleChange, held)
            assertEquals(ChangeResult.Refused, held.send())
            assertEquals(listOf("Lunch"), calendars.titles())
            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun anUndoIsStoredOnceThereIsRoomAgain() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            val held = calendars.events.hold { delete(alexEvent(lunch)) }
            device.full = true
            held.undo()
            device.full = false
            calendars.sync.refresh()

            start(device).sync.refresh()

            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun whatWaitedBeforeTheDeviceFilledUpStays() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            lateinit var key: EventKey
            calendars.events.save { key = create(ALEX_HOME, event("Lunch")) }
            device.full = true

            assertEquals(ChangeResult.Refused, calendars.events.save { patch(key, titled("Dinner")) })

            assertEquals(listOf("Lunch"), calendars.titles())
            device.full = false
            device.alex.offline = false
            start(device).sync.refresh()
            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun aNewEventIsNotSentUntilTheDeviceCouldNoteThatItGoes() =
        runTest {
            synced()
            device.alex.offline = true
            // A run that never reached the server, so nothing has gone out yet.
            val calendars = start(device)
            calendars.events.save { create(ALEX_HOME, event("Lunch")) }
            device.alex.offline = false
            device.full = true

            calendars.sendWaiting()

            assertEquals(emptyList(), server.titles())
            device.full = false
            start(device).sync.refresh()
            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun aNewCalendarIsNotSentUntilTheDeviceCouldNoteThatItGoes() =
        runTest {
            synced()
            device.alex.offline = true
            val calendars = start(device)
            StoredCalendarRepository(calendars, backgroundScope).create(ALEX_ACCOUNT, "Garden", "red")
            device.alex.offline = false
            device.full = true

            calendars.sendWaiting()

            assertEquals(1, server.calendars.size)
            device.full = false
            start(device).sync.refresh()
            assertEquals(2, server.calendars.size)
        }
}
