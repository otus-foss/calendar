package com.otusfoss.calendar.core.cache

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RecoveringCalendarCacheTest {
    private val event = CachedObject("a", "1", "event")

    @Test
    fun afterADiskThatFailsForGoodItContinuesInMemory() =
        runTest {
            var writes = 0
            val cache =
                RecoveringCalendarCache(
                    object : CalendarCache by InMemoryCalendarCache() {
                        override suspend fun write(
                            loginId: String,
                            changes: CacheWrite.() -> Unit,
                        ) {
                            writes += 1
                            throw CacheStorageException(IllegalStateException("disk full"))
                        }
                    },
                )

            assertFailsWith<CacheStorageException> { cache.write("alex") { put(CacheKind.Event, event) } }
            cache.write("alex") { putValue("state", "s1") }

            assertEquals(listOf(event), cache.readAll("alex", CacheKind.Event))
            assertEquals("s1", cache.value("alex", "state"))
            assertEquals(1, writes)
        }

    @Test
    fun aFailedReadIsAnEmptyCacheThatFillsAgain() =
        runTest {
            val cache =
                RecoveringCalendarCache(
                    object : CalendarCache by InMemoryCalendarCache() {
                        override suspend fun readAll(
                            loginId: String,
                            kind: CacheKind,
                            unopened: (accountId: String) -> Unit,
                        ): List<CachedObject> = throw CacheStorageException(IllegalStateException("corrupt"))
                    },
                )

            assertTrue(cache.readAll("alex", CacheKind.Event).isEmpty())
            cache.write("alex") { put(CacheKind.Event, event) }

            assertEquals(listOf(event), cache.readAll("alex", CacheKind.Event))
        }

    @Test
    fun aLockedDatabaseFailsOneWriteAndStaysInUse() =
        runTest {
            val stored = InMemoryCalendarCache()
            var locked = true
            val cache =
                RecoveringCalendarCache(
                    object : CalendarCache by stored {
                        override suspend fun write(
                            loginId: String,
                            changes: CacheWrite.() -> Unit,
                        ) {
                            if (locked) throw CacheStorageException(IllegalStateException("busy"), transient = true)
                            stored.write(loginId, changes)
                        }
                    },
                )

            assertFailsWith<CacheStorageException> { cache.write("alex") { putValue("state", "s1") } }
            locked = false
            cache.write("alex") { putValue("state", "s2") }

            assertEquals("s2", stored.value("alex", "state"))
        }

    @Test
    fun aLoginThatCannotBeErasedFromTheDiskFails() =
        runTest {
            val cache =
                RecoveringCalendarCache(
                    object : CalendarCache by InMemoryCalendarCache() {
                        override suspend fun forget(loginId: String): Unit =
                            throw CacheStorageException(IllegalStateException("locked"))
                    },
                )

            assertFailsWith<CacheStorageException> { cache.forget("alex") }
        }
}
