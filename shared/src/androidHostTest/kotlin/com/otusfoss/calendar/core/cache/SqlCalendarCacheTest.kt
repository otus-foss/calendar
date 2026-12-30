package com.otusfoss.calendar.core.cache

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Runs the cache contract on a real SQLite database, kept in memory. */
class SqlCalendarCacheTest : CalendarCacheContractTest() {
    override fun newCache(): CalendarCache = SqlCalendarCache(database())

    @Test
    fun whatOneCacheWroteTheNextReadsFromTheSameDatabase() =
        runTest {
            val driver = database()
            val event = CachedObject("a", "1", "event")
            SqlCalendarCache(driver).write("alex") { put(CacheKind.Event, event) }

            assertEquals(listOf(event), SqlCalendarCache(driver).readAll("alex", CacheKind.Event))
        }

    private fun database() = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { CalendarDatabase.Schema.create(it) }
}
