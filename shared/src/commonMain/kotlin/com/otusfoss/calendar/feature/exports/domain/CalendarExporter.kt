package com.otusfoss.calendar.feature.exports.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarKey

/** Writes calendars into a file, from the device's copy and without a server. */
fun interface CalendarExporter {
    /**
     * One calendar as an iCalendar file, several as an archive with a file for each. Null when a
     * calendar is gone, or when the device may not have all of its events.
     */
    suspend fun export(calendars: List<CalendarKey>): CalendarExport?
}

/** The [file] and how many [events] it holds. A series counts as one. */
class CalendarExport(
    val file: ExportedFile,
    val events: Int,
)
