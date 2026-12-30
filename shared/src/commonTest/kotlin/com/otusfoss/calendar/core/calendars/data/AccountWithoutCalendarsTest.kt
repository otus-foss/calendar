package com.otusfoss.calendar.core.calendars.data

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** An account whose first calendar is yet to be made. */
class AccountWithoutCalendarsTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    @Test
    fun anAccountWithoutCalendarsStaysWhereOneCanBeAdded() =
        runTest {
            server.calendars.clear()
            device.alex.account("b", "eli@cal.test", own = false).mayCreateCalendar = false
            device.alex.account("c", "nina@cal.test", own = false).readOnly = true
            val repository = synced(device)

            assertEquals(listOf(ALEX_ACCOUNT to emptyList()), repository.accounts().map { it.key to it.calendars })
            assertEquals(ChangeResult.Saved, repository.create(ALEX_ACCOUNT, "Work", "red"))

            val filled = repository.accounts { it.single().calendars.isNotEmpty() }.single()
            assertEquals(listOf("Work"), filled.calendars.map { it.name })
        }

    @Test
    fun anAccountShowsWithoutCalendarsOnlyOnceTheyWereRead() =
        runTest {
            device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "Calendar/get" } }

            assertEquals(emptyList(), synced(device).accounts())
        }

    @Test
    fun anAccountThatLostItsLastCalendarIsNotShownAlone() =
        runTest {
            val calendars = start(device)
            val repository = StoredCalendarRepository(calendars, backgroundScope)
            calendars.sync.refresh()
            assertFalse(repository.removed(ALEX_ACCOUNT).first())

            server.calendars.clear()
            calendars.sync.refresh()

            assertTrue(repository.removed(ALEX_ACCOUNT).first())
            assertEquals(ALEX_ACCOUNT, repository.accounts { it.single().calendars.isEmpty() }.single().key)
        }
}
