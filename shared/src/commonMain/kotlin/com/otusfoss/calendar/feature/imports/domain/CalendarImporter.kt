package com.otusfoss.calendar.feature.imports.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey

/** Puts the events of files into the calendars of an account. It needs its server. */
interface CalendarImporter {
    /** The `UID` of every event the device knows of in [account]. */
    fun knownUids(account: AccountKey): Set<String>

    /**
     * Imports [files] into [account] and tells nobody but the user, also of events with guests. While
     * more is to come, [onSaved] hears how many events the server has saved so far.
     */
    suspend fun import(
        account: AccountKey,
        files: List<FileImport>,
        onSaved: (Int) -> Unit = {},
    ): ImportResult
}

/** The [events] of [file] for one calendar. */
class FileImport(
    val file: CalendarFile,
    val events: List<FileEvent>,
    val into: ImportCalendar,
)

/** The calendar an import fills. */
sealed interface ImportCalendar {
    /** One to make once the server has read the file, so a failed import leaves no empty calendar. */
    data class New(
        val name: String,
        /** A CSS color. */
        val color: String,
    ) : ImportCalendar

    data class Existing(
        val id: String,
    ) : ImportCalendar
}

/** How many events an import saved, and how many it could not. Those that were there count as neither. */
data class ImportResult(
    val imported: Int = 0,
    val failed: Int = 0,
    /** Whether the server cannot read calendar files at all. */
    val unsupported: Boolean = false,
)
