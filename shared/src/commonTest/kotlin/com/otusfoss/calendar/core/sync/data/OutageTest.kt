package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.NINA_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What waits for a server that fails outlives it, however well another login's server works. */
class OutageTest {
    private val device = TestDevice(ALEX, NINA)
    private val alex = device.alex.accounts.getValue("a")
    private val nina = device.nina.accounts.getValue("a")

    @Test
    fun aWorkingServerDoesNotCountAgainstOneThatIsDown() =
        runTest {
            val lunch = alex.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            device.alex.offline = true
            repeat(RUNS) { calendars.events.save { patch(alexEvent(lunch), titled("Lunch $it")) } }
            device.alex.offline = false
            device.nina.broken = true
            calendars.events.save { create(NINA_HOME, event("Run")) }

            repeat(RUNS - 1) { run ->
                // Alex's server takes one change of each run and asks to wait with the next.
                var sets = 0
                device.alex.setError = { _, _ -> "rateLimit".takeIf { sets++ > 0 } }
                assertTrue(calendars.sendWaiting(), "Nina's change still waits after run $run")
                assertEquals(listOf("Lunch $run"), alex.titles())
            }
            device.alex.setError = { _, _ -> null }
            device.nina.broken = false
            calendars.sendWaiting()

            assertEquals(listOf("Lunch ${RUNS - 1}"), alex.titles())
            assertEquals(listOf("Run"), nina.titles())
        }

    private companion object {
        const val RUNS = 5
    }
}
