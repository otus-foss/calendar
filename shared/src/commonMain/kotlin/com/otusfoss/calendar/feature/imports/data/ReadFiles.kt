package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.OpenedFiles
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.feature.imports.domain.readCalendarFile

/** Reads the calendars in [files], also those inside ZIP archives. */
fun readFiles(files: List<PickedFile>): OpenedFiles {
    val read = files.flatMap { it.unpacked() }.map { it.name to it.calendar() }
    return OpenedFiles(read.mapNotNull { it.second }, read.filter { it.second == null }.map { it.first })
}

/** The calendar files in an archive. One without any stays as it is, and is then unreadable. */
private fun PickedFile.unpacked(): List<PickedFile> =
    bytes?.takeIf { it.isZip() }?.unzipCalendars()?.ifEmpty { null } ?: listOf(this)

private fun PickedFile.calendar(): CalendarFile? = bytes?.let { readCalendarFile(name, it.decodeToString()) }
