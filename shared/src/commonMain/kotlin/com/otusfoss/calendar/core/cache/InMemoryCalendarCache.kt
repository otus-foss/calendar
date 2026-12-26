package com.otusfoss.calendar.core.cache

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps the cache for the life of the process, for previews, tests, and a broken database. */
class InMemoryCalendarCache : CalendarCache {
    private data class Row(
        val kind: CacheKind,
        val accountId: String,
        val id: String,
    )

    private data class Login(
        val objects: Map<Row, String> = emptyMap(),
        val values: Map<String, String> = emptyMap(),
    )

    private val lock = Mutex()
    private var logins = emptyMap<String, Login>()

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
        unopened: (accountId: String) -> Unit,
    ): List<CachedObject> =
        lock.withLock {
            logins[loginId]
                ?.objects
                .orEmpty()
                .filterKeys { it.kind == kind }
                .map { (row, json) -> CachedObject(row.accountId, row.id, json) }
        }

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? = lock.withLock { logins[loginId]?.values?.get(key) }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) {
        lock.withLock {
            logins = logins + (loginId to Batch(logins[loginId] ?: Login()).apply(changes).login())
        }
    }

    override suspend fun forget(loginId: String) {
        lock.withLock { logins = logins - loginId }
    }

    /** One write on copies, so a write that throws keeps nothing. */
    private class Batch(
        login: Login,
    ) : CacheWrite {
        private val objects = login.objects.toMutableMap()
        private val values = login.values.toMutableMap()

        fun login() = Login(objects, values)

        override fun put(
            kind: CacheKind,
            item: CachedObject,
        ) {
            objects[Row(kind, item.accountId, item.id)] = item.json
        }

        override fun remove(
            kind: CacheKind,
            accountId: String,
            ids: Collection<String>,
        ) {
            ids.forEach { objects.remove(Row(kind, accountId, it)) }
        }

        override fun clear(
            kind: CacheKind,
            accountId: String,
        ) {
            objects.keys.removeAll { it.kind == kind && it.accountId == accountId }
        }

        override fun putValue(
            key: String,
            value: String?,
        ) {
            if (value == null) values.remove(key) else values[key] = value
        }
    }
}
