package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CacheStorageException
import com.otusfoss.calendar.core.cache.CacheWrite
import com.otusfoss.calendar.core.cache.CachedObject
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.calendar.core.cache.SealedCalendarCache
import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.LockableCache
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.core.storage.MarkingTextCipher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the device could not read of its own copy comes back from the server. */
class UnreadCopyTest {
    private val kept = InMemoryCalendarCache()

    private fun DeviceCalendars.titles() =
        events.events.value
            .orEmpty()
            .values
            .mapNotNull { it.title }

    @Test
    fun eventsOfADatabaseLockedAtTheStartComeBackWithTheNextSync() =
        runTest {
            val cache = LockableCache(kept)
            val device = TestDevice(cache = cache)
            device.alex.accounts
                .getValue("a")
                .putEvent(event("Lunch"))
            start(device).sync.refresh()

            cache.locked = true
            val restarted = start(device)
            restarted.copy.read()
            cache.locked = false
            restarted.sync.refresh()

            assertEquals(listOf("Lunch"), restarted.titles())
        }

    @Test
    fun theKeptCopyIsReadAgainOnceTheDatabaseOpensAlsoOffline() =
        runTest {
            val cache = LockableCache(kept)
            val device = TestDevice(cache = cache)
            device.alex.accounts
                .getValue("a")
                .putEvent(event("Lunch"))
            start(device).sync.refresh()

            cache.locked = true
            val restarted = start(device)
            restarted.copy.read()
            cache.locked = false
            device.alex.offline = true
            restarted.sync.refresh()

            assertEquals(listOf("Lunch"), restarted.titles())
        }

    @Test
    fun anEventRowThatNoLongerOpensIsReadFromTheServerAgain() =
        runTest {
            val device = TestDevice(cache = SealedCalendarCache(kept, MarkingTextCipher(), EmptyCoroutineContext))
            val lunch =
                device.alex.accounts
                    .getValue("a")
                    .putEvent(event("Lunch"))
            start(device).sync.refresh()
            kept.write(ALEX.id) { put(CacheKind.Event, CachedObject("a", lunch, "broken")) }

            val restarted = start(device)
            restarted.sync.refresh()

            assertEquals(listOf("Lunch"), restarted.titles())
        }

    @Test
    fun eventsOfAnAccountListThatNoLongerOpensAreReadAgain() =
        runTest {
            val device = TestDevice(cache = SealedCalendarCache(kept, MarkingTextCipher(), EmptyCoroutineContext))
            device.alex.accounts
                .getValue("a")
                .putEvent(event("Lunch"))
            start(device).sync.refresh()
            kept.write(ALEX.id) { putValue(ACCOUNTS, "broken") }

            val restarted = start(device)
            restarted.sync.refresh()

            assertEquals(listOf("Lunch"), restarted.titles())
        }

    @Test
    fun aPageThatDidNotReachTheDiskIsReadAgainAfterARestart() =
        runTest {
            // The writes since the changes were asked for: the calendars, then each page.
            var writes: Int? = null
            val cache =
                object : CalendarCache by kept {
                    override suspend fun write(
                        loginId: String,
                        changes: CacheWrite.() -> Unit,
                    ) {
                        writes = writes?.plus(1)
                        if (writes == 2) throw CacheStorageException(IllegalStateException("locked"))
                        kept.write(loginId, changes)
                    }
                }
            val device = TestDevice(cache = cache)
            val server = device.alex.accounts.getValue("a")
            start(device).sync.refresh()
            device.alex.objectLimit = 1
            device.alex.beforeAnswer = { names ->
                if ("CalendarEvent/changes" in names && writes == null) writes = 0
            }
            listOf("One", "Two").forEach { server.putEvent(event(it)) }
            start(device).sync.refresh()

            val restarted = start(device)
            restarted.sync.refresh()

            assertEquals(setOf("One", "Two"), restarted.titles().toSet())
        }

    @Test
    fun anAccountMissingFromAListThatNoLongerOpensIsNotRemoved() = missesNoAccount { putValue(ACCOUNTS, "broken") }

    @Test
    fun anAccountWhoseCalendarsNoLongerOpenIsNotRemoved() =
        missesNoAccount { put(CacheKind.Calendar, CachedObject("a", "home", "broken")) }

    /** After [damage] the account does not show, but counts as removed only once the server drops it. */
    private fun missesNoAccount(damage: CacheWrite.() -> Unit) =
        runTest {
            val device = TestDevice(cache = SealedCalendarCache(kept, MarkingTextCipher(), EmptyCoroutineContext))
            start(device).sync.refresh()
            kept.write(ALEX.id, damage)

            val restarted = start(device)
            val calendars = StoredCalendarRepository(restarted, backgroundScope)
            restarted.copy.read()
            assertEquals(emptyList(), calendars.accounts.first { it != null }, "the damage hides the account")
            assertFalse(calendars.removed(ALEX_ACCOUNT).first())

            device.alex.accounts.clear()
            device.alex.account("b", "nina@cal.test", own = false)
            restarted.sync.refresh()
            assertTrue(calendars.removed(ALEX_ACCOUNT).first())
        }
}
