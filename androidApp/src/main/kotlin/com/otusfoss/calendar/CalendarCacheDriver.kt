package com.otusfoss.calendar

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.otusfoss.calendar.core.cache.CalendarDatabase

/**
 * The driver of the calendar cache in the database [name]. It writes ahead to a log, so a page can
 * read while a sync is being saved. A row's window is [WINDOW_BYTES], since one event with a long
 * text or many changed dates can pass Android's default of 2 MB.
 */
internal fun calendarCacheDriver(
    context: Context,
    name: String,
): SqlDriver =
    AndroidSqliteDriver(
        CalendarDatabase.Schema,
        context,
        name,
        callback =
            object : AndroidSqliteDriver.Callback(CalendarDatabase.Schema) {
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    db.enableWriteAheadLogging()
                }
            },
        windowSizeBytes = WINDOW_BYTES,
    )

private const val WINDOW_BYTES = 8L * 1024 * 1024
