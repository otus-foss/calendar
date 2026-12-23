package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** An event made and deleted before the server had it never gets there. */
class UnmadeEventTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    /** An app that synced, lost the network, and then made a lunch with people. */
    private suspend fun TestScope.madeOffline(): Pair<DeviceCalendars, EventKey> {
        val calendars = start(device).also { it.sync.refresh() }
        device.alex.offline = true
        lateinit var key: EventKey
        calendars.events.save { key = create(ALEX_HOME, event("Lunch"), notify = true) }
        return calendars to key
    }

    private suspend fun DeviceCalendars.reconnect() {
        device.alex.offline = false
        assertEquals(false, sendWaiting())
    }

    @Test
    fun nobodyIsInvitedToAnEventDeletedOffline() =
        runTest {
            val (calendars, lunch) = madeOffline()

            calendars.events.save { delete(lunch, notify = true) }
            assertNull(
                calendars.events.events.value
                    ?.get(lunch),
            )
            calendars.reconnect()

            assertEquals(0, device.alex.calls("CalendarEvent/set"))
            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun aDeletionPastItsUndoTimeDropsTheEventToo() =
        runTest {
            val (calendars, lunch) = madeOffline()

            calendars.events.hold { delete(lunch) }.send()
            calendars.reconnect()

            assertEquals(0, device.alex.calls("CalendarEvent/set"))
        }

    @Test
    fun aDeletionThatIsUndoneLeavesTheEventToBeMade() =
        runTest {
            val (calendars, lunch) = madeOffline()

            val held = calendars.events.hold { delete(lunch) }
            calendars.sendWaiting()
            held.undo()
            calendars.reconnect()

            assertEquals(listOf("Lunch"), server.titles())
        }
}
