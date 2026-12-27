package com.otusfoss.calendar.core.calendars.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.QUEUE_MAX_TRIES
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A change of a calendar whose outcome the server cannot be asked about waits until it can. */
class UnreadCalendarAnswerTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")
    private lateinit var calendars: DeviceCalendars

    private suspend fun TestScope.synced(): StoredCalendarRepository {
        calendars = start(device).also { it.sync.refresh() }
        return StoredCalendarRepository(calendars, backgroundScope)
    }

    private fun listingFails() {
        device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "Calendar/get" } }
    }

    private fun names() = server.calendars.values.map { it["name"] }

    @Test
    fun aDefaultThatCannotBeReadBackWaitsAndIsRefusedOnceItDidNotStand() =
        runTest {
            val work = CalendarKey(ALEX_ACCOUNT, server.addCalendar("Work", "work"))
            val repository = synced()
            device.alex.setError = { _, id -> "forbidden".takeIf { id == "work" } }
            listingFails()

            assertEquals(ChangeResult.Waiting, repository.makeDefault(work))

            device.alex.methodError = { _, _ -> null }
            calendars.sendWaiting()
            val shown = repository.accounts { list -> list.flatMap { it.calendars }.none { it.defaultWaits } }
            assertEquals(listOf(ALEX_HOME), shown.flatMap { it.calendars }.filter { it.accountDefault }.map { it.key })
            assertFalse(calendars.hasWaiting)
        }

    @Test
    fun aNewCalendarThatCannotBeLookedUpWaitsAlsoAfterThreeTries() =
        runTest {
            val repository = synced()
            device.alex.losesAnswer = { "Calendar/set" in it }
            repository.create(ALEX_ACCOUNT, "Garden", "red")
            device.alex.losesAnswer = { false }
            listingFails()

            repeat(QUEUE_MAX_TRIES) { calendars.sendWaiting() }

            assertTrue(calendars.hasWaiting)
            device.alex.methodError = { _, _ -> null }
            calendars.sendWaiting()
            assertEquals(listOf(JsonPrimitive("Home"), JsonPrimitive("Garden")), names())
            assertFalse(calendars.hasWaiting)
        }

    @Test
    fun aNewCalendarTheServerMadeAtTheLastTryIsNotRefused() =
        runTest {
            val repository = synced()
            var sent = 0
            // Twice it fails without making anything, then it makes the calendar and still fails.
            device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "Calendar/set" && ++sent < 3 } }
            device.alex.failsAfter = { method, _ -> method == "Calendar/set" }
            repository.create(ALEX_ACCOUNT, "Garden", "red")

            repeat(QUEUE_MAX_TRIES - 1) { calendars.sendWaiting() }

            assertEquals(listOf(JsonPrimitive("Home"), JsonPrimitive("Garden")), names())
            assertFalse(calendars.hasWaiting)
            assertEquals(emptyMap(), calendars.copy.state.value.unheard)
        }
}
