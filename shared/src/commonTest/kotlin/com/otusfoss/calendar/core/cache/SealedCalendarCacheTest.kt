package com.otusfoss.calendar.core.cache

import com.otusfoss.core.storage.MarkingTextCipher
import com.otusfoss.core.storage.isSealedText
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SealedCalendarCacheTest : CalendarCacheContractTest() {
    private val kept = InMemoryCalendarCache()
    private val cipher = MarkingTextCipher()

    override fun newCache(): CalendarCache = SealedCalendarCache(InMemoryCalendarCache(), cipher)

    @Test
    fun whatIsKeptIsSealed() =
        runTest {
            SealedCalendarCache(kept, cipher).write("alex") {
                put(CacheKind.Event, CachedObject("a", "1", "lunch with Nina"))
                putValue("accounts", "alex@cal.test")
            }

            assertTrue(isSealedText(kept.readAll("alex", CacheKind.Event).single().json))
            assertTrue(isSealedText(checkNotNull(kept.value("alex", "accounts"))))
        }

    @Test
    fun aRowKeptUnsealedOrCopiedFromAnotherPlaceReadsAsMissing() =
        runTest {
            val cache = SealedCalendarCache(kept, cipher)
            cache.write("alex") {
                put(CacheKind.Event, CachedObject("a", "1", "first"))
                putValue("state", "s1")
            }
            val first = kept.readAll("alex", CacheKind.Event).single().json
            val state = checkNotNull(kept.value("alex", "state"))
            kept.write("alex") {
                put(CacheKind.Event, CachedObject("a", "2", first))
                put(CacheKind.Event, CachedObject("b", "1", first))
                put(CacheKind.Event, CachedObject("a", "3", "plain"))
                putValue("other", state)
            }
            kept.write("nina") { put(CacheKind.Event, CachedObject("a", "1", first)) }

            assertEquals(listOf(CachedObject("a", "1", "first")), cache.readAll("alex", CacheKind.Event))
            assertEquals(emptyList(), cache.readAll("nina", CacheKind.Event))
            assertNull(cache.value("alex", "other"))
        }
}
