package com.otusfoss.calendar.core.cache

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * Keeps the cache in an SQLite database through [driver], so it outlives the process. Platform
 * entry points create the driver for [CalendarDatabase.Schema]. Every call runs on [Dispatchers.IO].
 */
class SqlCalendarCache(
    driver: SqlDriver,
) : CalendarCache {
    private val database = CalendarDatabase(driver)
    private val objects = database.cachedObjectQueries
    private val values = database.cachedValueQueries

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
        unopened: (accountId: String) -> Unit,
    ): List<CachedObject> =
        io {
            objects
                .readKind(loginId, kind.name) { accountId, id, json -> CachedObject(accountId, id, json) }
                .executeAsList()
        }

    override suspend fun value(
        loginId: String,
        key: String,
    ): String? = io { values.read(loginId, key).executeAsOneOrNull() }

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) {
        io { database.transaction { SqlWrite(loginId).changes() } }
    }

    override suspend fun forget(loginId: String) {
        io {
            database.transaction {
                objects.forgetLogin(loginId)
                values.forgetLogin(loginId)
            }
        }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { cacheStorage(block) }

    /** Runs each change at once, inside the transaction [write] opened. */
    private inner class SqlWrite(
        private val loginId: String,
    ) : CacheWrite {
        override fun put(
            kind: CacheKind,
            item: CachedObject,
        ) {
            objects.upsert(loginId, item.accountId, kind.name, item.id, item.json)
        }

        override fun remove(
            kind: CacheKind,
            accountId: String,
            ids: Collection<String>,
        ) {
            ids.chunked(MAX_IDS_PER_QUERY).forEach { objects.deleteByIds(loginId, kind.name, accountId, it) }
        }

        override fun clear(
            kind: CacheKind,
            accountId: String,
        ) {
            objects.deleteKind(loginId, kind.name, accountId)
        }

        override fun putValue(
            key: String,
            value: String?,
        ) {
            if (value == null) values.delete(loginId, key) else values.upsert(loginId, key, value)
        }
    }

    private companion object {
        /**
         * Ids bound in one `IN` list. Older Android releases ship SQLite builds that allow only 999
         * bound variables per statement, and the login, kind, and account take three more.
         */
        const val MAX_IDS_PER_QUERY = 500
    }
}
