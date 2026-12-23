package com.otusfoss.calendar.feature.imports.domain

/** A file from outside the app. [bytes] is null when it could not be read. */
class PickedFile(
    val name: String,
    val bytes: ByteArray?,
)

/** Lets the user pick calendar files; empty when they pick none. */
fun interface CalendarFilePicker {
    suspend fun pick(): List<PickedFile>
}

/** The most a picked file may hold, packed or not. A calendar of 10,000 events takes about 4 MB. */
const val MAX_FILE_BYTES = 64 * 1024 * 1024
