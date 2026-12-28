package com.otusfoss.calendar.feature.imports.domain

import com.otusfoss.calendar.core.files.PRODUCT_ID

/**
 * One iCalendar file (RFC 5545), split into its [events] but not understood: the server reads them.
 * So the app can say what the file holds, leave out what the user has, and send it in parts.
 */
class CalendarFile(
    /** The calendar's name as the file gives it, or the file's own without one. */
    val name: String,
    val events: List<FileEvent>,
    /** The file's `VTIMEZONE` components, which its events refer to. */
    private val timeZones: String = "",
    /** The calendar's color as the file gives it, such as `blue`, `#3d6fe3` or Apple's `#3D6FE3FF`. */
    val color: String? = null,
) {
    /** An iCalendar file with only [events] of this one. */
    fun with(events: List<FileEvent>): String =
        events.joinToString("", "$HEADER$timeZones", "$END_CALENDAR\r\n") { it.text }
}

/** An event with every date of it that was moved: the `VEVENT` components that share [uid]. */
class FileEvent(
    val uid: String,
    val text: String,
)

/** The uid an event gets that is one [date] of the [series] without the series. */
internal fun loneDateUid(
    series: String,
    date: String,
) = "$series-$date"

internal const val BEGIN_CALENDAR = "BEGIN:VCALENDAR"
internal const val END_CALENDAR = "END:VCALENDAR"
private const val HEADER = "$BEGIN_CALENDAR\r\nVERSION:2.0\r\nPRODID:$PRODUCT_ID\r\n"
