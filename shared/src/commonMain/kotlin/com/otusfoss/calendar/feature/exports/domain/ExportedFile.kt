package com.otusfoss.calendar.feature.exports.domain

/** A file for the user to save. */
class ExportedFile(
    val name: String,
    val type: ExportedFileType,
    val bytes: ByteArray,
)

enum class ExportedFileType(
    val mimeType: String,
) {
    /** One calendar as iCalendar text (RFC 5545). */
    Calendar("text/calendar"),

    /** A ZIP archive with a file for each calendar. */
    Archive("application/zip"),
}

/** Saves a file where the user picks: true once it is saved, false when that fails, null when they cancel. */
fun interface CalendarFileSaver {
    suspend fun save(file: ExportedFile): Boolean?
}
