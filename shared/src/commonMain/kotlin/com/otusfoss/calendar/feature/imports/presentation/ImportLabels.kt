package com.otusfoss.calendar.feature.imports.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.events.presentation.counted
import com.otusfoss.calendar.core.events.presentation.grouped
import com.otusfoss.calendar.feature.imports.domain.ImportResult
import com.otusfoss.calendar.feature.imports.domain.ImportTarget
import com.otusfoss.calendar.feature.imports.domain.PlannedFile

/** What the toast says once an import ends. */
internal val ImportResult.text: String
    get() =
        when {
            unsupported -> "This server can't read calendar files"
            imported == 0 && failed == 0 -> "Everything is already here"
            failed == 0 -> "Imported ${counted(imported, "event")}"
            imported == 0 -> "Couldn't import ${counted(failed, "event")}"
            else -> "Imported ${counted(imported, "event")}, couldn't import ${failed.grouped()}"
        }

internal fun unreadableText(names: List<String>): String =
    "Couldn't read ${names.singleOrNull() ?: counted(names.size, "file")}"

/** How many events the file holds and, under it, how many of them the account has. */
internal val PlannedFile.detail: String
    get() =
        listOfNotNull(
            counted(file.events.size, "event"),
            "${alreadyHere.grouped()} already here".takeIf { alreadyHere > 0 },
        ).joinToString("\n")

internal fun ImportTarget.label(account: CalendarAccount?): String =
    when (this) {
        ImportTarget.NewCalendar -> "New calendar"
        is ImportTarget.Existing -> listOfNotNull(account).find(calendar)?.name ?: UNSET
        ImportTarget.Nowhere -> "Don't import"
        ImportTarget.Unset -> UNSET
    }

private const val UNSET = "None"
