package com.otusfoss.calendar.core.cache

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** What every [CalendarCache] promises. Each implementation's test runs these against a new cache. */
abstract class CalendarCacheContractTest {
    abstract fun newCache(): CalendarCache

    @Test
    fun keepsEachLoginAccountAndKindApart() =
        runTest {
            val cache = newCache()
            cache.write("alex") {
                put(CacheKind.Event, CachedObject("a", "1", "alex event"))
                put(CacheKind.Event, CachedObject("b", "1", "shared event"))
                put(CacheKind.Calendar, CachedObject("a", "1", "alex calendar"))
            }
            cache.write("nina") { put(CacheKind.Event, CachedObject("a", "1", "nina event")) }

            assertEquals(
                setOf(CachedObject("a", "1", "alex event"), CachedObject("b", "1", "shared event")),
                cache.readAll("alex", CacheKind.Event).toSet(),
            )
            assertEquals(listOf(CachedObject("a", "1", "alex calendar")), cache.readAll("alex", CacheKind.Calendar))
            assertEquals(listOf(CachedObject("a", "1", "nina event")), cache.readAll("nina", CacheKind.Event))
            assertEquals(emptyList(), cache.readAll("eli", CacheKind.Event))
        }

    @Test
    fun putReplacesTheObjectSavedBefore() =
        runTest {
            val cache = newCache()
            cache.write("alex") { put(CacheKind.Event, CachedObject("a", "1", "old")) }
            cache.write("alex") { put(CacheKind.Event, CachedObject("a", "1", "new")) }

            assertEquals(listOf(CachedObject("a", "1", "new")), cache.readAll("alex", CacheKind.Event))
        }

    @Test
    fun aWriteThatFailsSavesNothing() =
        runTest {
            val cache = newCache()
            cache.write("alex") {
                put(CacheKind.Event, CachedObject("a", "1", "old"))
                putValue("state", "s1")
            }

            assertFailsWith<IllegalStateException> {
                cache.write("alex") {
                    put(CacheKind.Event, CachedObject("a", "1", "new"))
                    put(CacheKind.Event, CachedObject("a", "2", "added"))
                    putValue("state", "s2")
                    error("interrupted")
                }
            }

            assertEquals(listOf(CachedObject("a", "1", "old")), cache.readAll("alex", CacheKind.Event))
            assertEquals("s1", cache.value("alex", "state"))
        }

    @Test
    fun removeAndClearTouchOnlyTheirAccountAndKind() =
        runTest {
            val cache = newCache()
            cache.write("alex") {
                listOf("1", "2", "3").forEach { put(CacheKind.Event, CachedObject("a", it, it)) }
                put(CacheKind.Event, CachedObject("b", "1", "other account"))
                put(CacheKind.Calendar, CachedObject("a", "1", "calendar"))
            }

            cache.write("alex") { remove(CacheKind.Event, "a", listOf("1", "3", "missing")) }
            assertEquals(setOf("2", "other account"), cache.readAll("alex", CacheKind.Event).map { it.json }.toSet())

            cache.write("alex") { clear(CacheKind.Event, "a") }
            assertEquals(listOf("other account"), cache.readAll("alex", CacheKind.Event).map { it.json })
            assertEquals(listOf("calendar"), cache.readAll("alex", CacheKind.Calendar).map { it.json })
        }

    @Test
    fun removesMoreIdsThanOneStatementHolds() =
        runTest {
            val cache = newCache()
            val ids = (1..MANY).map { "e$it" }
            cache.write("alex") { ids.forEach { put(CacheKind.Event, CachedObject("a", it, it)) } }

            cache.write("alex") { remove(CacheKind.Event, "a", ids.drop(1)) }

            assertEquals(listOf("e1"), cache.readAll("alex", CacheKind.Event).map { it.id })
        }

    @Test
    fun valuesAreSavedReplacedAndRemoved() =
        runTest {
            val cache = newCache()
            cache.write("alex") { putValue("state", "s1") }
            assertEquals("s1", cache.value("alex", "state"))
            assertNull(cache.value("nina", "state"))

            cache.write("alex") { putValue("state", "s2") }
            assertEquals("s2", cache.value("alex", "state"))

            cache.write("alex") { putValue("state", null) }
            assertNull(cache.value("alex", "state"))
        }

    @Test
    fun forgetRemovesOneLoginWholly() =
        runTest {
            val cache = newCache()
            listOf("alex", "nina").forEach { login ->
                cache.write(login) {
                    put(CacheKind.Event, CachedObject("a", "1", login))
                    putValue("state", login)
                }
            }

            cache.forget("alex")

            assertEquals(emptyList(), cache.readAll("alex", CacheKind.Event))
            assertNull(cache.value("alex", "state"))
            assertEquals(listOf("nina"), cache.readAll("nina", CacheKind.Event).map { it.json })
            assertEquals("nina", cache.value("nina", "state"))
        }

    private companion object {
        const val MANY = 1_200
    }
}
