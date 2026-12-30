package com.otusfoss.calendar.core.cache

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.core.storage.TextCipher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Seals every object and value with [cipher] before [cache] keeps it, so the calendars in the
 * device's database cannot be read from its file. Logins, account ids, kinds, and object ids stay
 * as they are, so the database still finds rows. Each text is tied to its place, so a row copied
 * over another does not open. A row that does not open, as after the device's key was lost, reads
 * as missing. Opening runs on [opening], since a calendar holds thousands of events. Without
 * it opening keeps the place its caller has in the app's CPU work, and else counts as on screen.
 */
class SealedCalendarCache(
    private val cache: CalendarCache,
    private val cipher: TextCipher,
    private val opening: CoroutineContext? = null,
) : CalendarCache {
    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
        unopened: (accountId: String) -> Unit,
    ): List<CachedObject> {
        val sealed = cache.readAll(loginId, kind)
        return withContext(place()) {
            sealed.mapNotNull { item ->
                ensureActive()
                val context = objectContext(loginId, kind, item.accountId, item.id)
                val json = cipher.open(item.json, context)
                if (json == null) unopened(item.accountId)
                json?.let { item.copy(json = it) }
            }
        }
    }

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? =
        cache.value(loginId, key)?.let { sealed ->
            withContext(place()) { cipher.open(sealed, valueContext(loginId, key)) }
        }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) = cache.write(loginId) { SealedWrite(this, loginId).changes() }

    override suspend fun forget(loginId: String) = cache.forget(loginId)

    private suspend fun place(): CoroutineContext = opening ?: CpuScheduler.shared.inherited(WorkPriority.High)

    private inner class SealedWrite(
        private val write: CacheWrite,
        private val loginId: String,
    ) : CacheWrite by write {
        override fun put(
            kind: CacheKind,
            item: CachedObject,
        ) {
            val context = objectContext(loginId, kind, item.accountId, item.id)
            write.put(kind, item.copy(json = cipher.seal(item.json, context)))
        }

        override fun putValue(
            key: String,
            value: String?,
        ) = write.putValue(key, value?.let { cipher.seal(it, valueContext(loginId, key)) })
    }
}

private fun objectContext(
    loginId: String,
    kind: CacheKind,
    accountId: String,
    id: String,
) = "object/${loginId.length}:$loginId/${kind.name}/${accountId.length}:$accountId/$id"

private fun valueContext(
    loginId: String,
    key: String,
) = "value/${loginId.length}:$loginId/$key"
