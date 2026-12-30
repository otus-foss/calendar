package com.otusfoss.calendar.core.cache

import app.cash.sqldelight.db.SqlDriver
import com.otusfoss.core.storage.TextCipher

/** The cache of a device: an SQLite database through [driver], sealed by [cipher], that survives a broken file. */
fun deviceCalendarCache(
    driver: SqlDriver,
    cipher: TextCipher,
): CalendarCache = RecoveringCalendarCache(SealedCalendarCache(SqlCalendarCache(driver), cipher))
