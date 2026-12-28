package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Only a removal that went through loses what never reached the server. */
class StoppedRemovalTest {
    private var removal: Job? = null

    /** The screen that removes the login goes while the cache is erased. */
    private val cache =
        object : CalendarCache by InMemoryCalendarCache() {
            override suspend fun forget(loginId: String) {
                removal?.cancel()
            }
        }
    private val device = TestDevice(cache = cache)
    private val server = device.alex.accounts.getValue("a")

    @Test
    fun aRemovalStoppedHalfwayKeepsTheEventsThatWait() =
        runTest {
            val calendars = start(device)
            calendars.sync.refresh()
            device.alex.offline = true
            calendars.events.save { create(ALEX_HOME, event("Lunch")) }

            val accounts = device.accounts(calendars)
            removal = launch(start = CoroutineStart.LAZY) { accounts.remove(ALEX.id) }
            removal?.join()

            assertTrue(device.logins.logins().any { it.id == ALEX.id }, "the account is still signed in")
            assertEquals(1, calendars.waitingCount(ALEX.id))
            device.alex.offline = false
            start(device).sync.refresh()
            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun aFinishedRemovalDropsThem() =
        runTest {
            val calendars = start(device)
            calendars.sync.refresh()
            device.alex.offline = true
            calendars.events.save { create(ALEX_HOME, event("Lunch")) }

            device.accounts(calendars).remove(ALEX.id)

            assertEquals(0, calendars.waitingCount(ALEX.id))
            assertEquals(0, start(device).waitingCount(ALEX.id))
            assertEquals(emptyMap(), calendars.events.events.value)
        }

    @Test
    fun aRemovalThatEndedAfterTheCredentialsWentDropsTheRestAtTheNextStart() =
        runTest {
            // Unlike the class's cache, this one is erased by the removal.
            val device = TestDevice()
            val server = device.alex.accounts.getValue("a")
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            device.alex.offline = true
            calendars.events.save { delete(alexEvent(lunch)) }
            // The app ends between the credentials and the rest.
            calendars.removing(ALEX.id)
            device.logins.remove(ALEX.id)

            assertEquals(0, start(device).waitingCount(ALEX.id))

            device.logins.save(ALEX, "secret")
            device.alex.offline = false
            start(device).sync.refresh()
            assertEquals(listOf("Lunch"), server.titles())
        }

    @Test
    fun aListOfLoginsThatNoLongerReadsKeepsWhatWaits() =
        runTest {
            val calendars = start(device)
            calendars.sync.refresh()
            device.alex.offline = true
            calendars.events.save { create(ALEX_HOME, event("Lunch")) }
            device.logins.remove(ALEX.id)

            assertEquals(1, start(device).waitingCount(ALEX.id))
        }
}
