package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.OpenedFiles
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.feature.imports.domain.readCalendarFile

/** Reads the calendars in [files], also those inside ZIP archives. */
fun readFiles(files: List<PickedFile>): OpenedFiles {
    val room = UnpackRoom()
    val read = files.flatMap { it.unpacked(room) }.map { it.name to it.calendar() }
    return OpenedFiles(read.mapNotNull { it.second }, read.filter { it.second == null }.map { it.first })
}

/** The calendar files in an archive. One without any stays as it is, and is then unreadable. */
private fun PickedFile.unpacked(room: UnpackRoom): List<PickedFile> =
    bytes?.takeIf { it.isZip() }?.unzipCalendars(room)?.ifEmpty { null } ?: listOf(this)

private fun PickedFile.calendar(): CalendarFile? =
    bytes?.let { readCalendarFile(name, it.withWholeCharacters().decodeToString()) }

/** A writer may fold inside the bytes of a character (RFC 5545, section 3.1), which decoding would break. */
private fun ByteArray.withWholeCharacters(): ByteArray {
    val kept = ByteArray(size)
    var length = 0
    var at = 0
    while (at < size) {
        val fold = foldAt(at)
        if (fold > 0 && isInsideCharacter(at + fold)) at += fold else kept[length++] = this[at++]
    }
    return kept.copyOf(length)
}

/** How many bytes the fold at [at] takes: the line end and the space or tab; 0 where there is none. */
private fun ByteArray.foldAt(at: Int): Int {
    val end = if (getOrNull(at) == CARRIAGE_RETURN) at + 1 else at
    val space = getOrNull(end + 1)
    return if (getOrNull(end) == LINE_FEED && (space == SPACE || space == TAB)) end + 2 - at else 0
}

/** Whether the byte at [at] is a later one of a character, which UTF-8 marks with the bits `10`. */
private fun ByteArray.isInsideCharacter(at: Int): Boolean =
    getOrNull(at)?.let { it.toInt() and TOP_TWO_BITS == LATER_BYTE } == true

private const val TOP_TWO_BITS = 0xC0
private const val LATER_BYTE = 0x80
private const val CARRIAGE_RETURN = '\r'.code.toByte()
private const val LINE_FEED = '\n'.code.toByte()
private const val SPACE = ' '.code.toByte()
private const val TAB = '\t'.code.toByte()
