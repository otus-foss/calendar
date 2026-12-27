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

/** The most the files of one import may hold, packed or not. A calendar of 10,000 events takes about 4 MB. */
const val MAX_FILE_BYTES = 64 * 1024 * 1024

/**
 * Reads [sources] one after another. They share [MAX_FILE_BYTES], so many large files cannot fill
 * the memory: [read] gets what is still free and gives no bytes for a file that needs more.
 */
inline fun <T> readWithinLimit(
    sources: List<T>,
    read: (source: T, room: Int) -> PickedFile,
): List<PickedFile> {
    var room = MAX_FILE_BYTES
    return sources.map { source ->
        val file = read(source, room)
        room -= file.bytes?.size ?: 0
        file
    }
}
