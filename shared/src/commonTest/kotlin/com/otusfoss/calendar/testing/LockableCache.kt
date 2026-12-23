package com.otusfoss.calendar.testing

import com.otusfoss.calendar.core.cache.CacheStorageException
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache

/** A database that can be locked, so that reading it fails until it opens again. */
class LockableCache(
    private val cache: CalendarCache = InMemoryCalendarCache(),
) : CalendarCache by cache {
    var locked = false

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? {
        if (locked) throw CacheStorageException(IllegalStateException("locked"))
        return cache.value(loginId, key)
    }
}
