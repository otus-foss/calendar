package com.otusfoss.calendar.core.cache

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/**
 * Continues with an empty memory cache after a permanent disk failure. Sync then reads everything
 * again into it; the broken database is not tried again until the process restarts. A transient
 * lock fails only its own operation. Removing a login still erases its disk data.
 */
class RecoveringCalendarCache(
    private val disk: CalendarCache,
) : CalendarCache {
    private val lock = Mutex()

    @Volatile private var active = disk
    private val fallback by lazy { InMemoryCalendarCache() }

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
        unopened: (accountId: String) -> Unit,
    ): List<CachedObject> = recovering(reportFailure = false) { readAll(loginId, kind, unopened) }

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? = recovering(reportFailure = false) { value(loginId, key) }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ): Unit = lock.withLock { recovering(reportFailure = true) { write(loginId, changes) } }

    override suspend fun forget(loginId: String) {
        lock.withLock {
            if (active !== disk) active.forget(loginId)
            disk.forget(loginId)
        }
    }

    private suspend fun <T> recovering(
        reportFailure: Boolean,
        operation: suspend CalendarCache.() -> T,
    ): T {
        val used = active
        return try {
            used.operation()
        } catch (unavailable: CacheStorageException) {
            if (unavailable.transient || used !== disk) throw unavailable
            val result = fallback.also { active = it }.operation()
            if (reportFailure) throw unavailable
            result
        }
    }
}
