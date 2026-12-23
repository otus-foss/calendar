package com.otusfoss.calendar.feature.imports.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.defaultCalendar
import com.otusfoss.calendar.core.calendars.domain.writable

/** Where the events of one file go. */
sealed interface ImportTarget {
    /** A new calendar with the file's name. */
    data object NewCalendar : ImportTarget

    data class Existing(
        val calendar: CalendarKey,
    ) : ImportTarget

    data object Nowhere : ImportTarget
}

/** What an import into one account does with [file]: its [fresh] events go to [target]. */
data class PlannedFile(
    val file: CalendarFile,
    /** The events the account does not have yet. */
    val fresh: List<FileEvent>,
    val target: ImportTarget,
) {
    val alreadyHere: Int get() = file.events.size - fresh.size
    val imports: Boolean get() = target != ImportTarget.Nowhere
}

/** Where the account can take events from a file, in the order to offer it. */
val CalendarAccount.importTargets: List<ImportTarget>
    get() =
        listOfNotNull(ImportTarget.NewCalendar.takeIf { mayCreateCalendar }) +
            writable.map { ImportTarget.Existing(it.key) }

/**
 * The import of [files] into [account], which already has the events [known]. A file goes where
 * the user [picked] while the account offers that, else into a new calendar. One without anything
 * new goes nowhere, so importing it again leaves no empty calendar.
 */
fun plannedImport(
    files: List<CalendarFile>,
    account: CalendarAccount,
    known: Set<String>,
    picked: Map<CalendarFile, ImportTarget>,
): List<PlannedFile> {
    val offered = account.importTargets
    val usual = if (account.mayCreateCalendar) ImportTarget.NewCalendar else account.usualCalendar()
    return files.map { file ->
        val fresh = file.events.filterNot { it.uid in known }
        val wanted = picked[file]?.takeIf { it in offered || it == ImportTarget.Nowhere } ?: usual
        PlannedFile(file, fresh, if (fresh.isEmpty()) ImportTarget.Nowhere else wanted)
    }
}

private fun CalendarAccount.usualCalendar(): ImportTarget =
    listOf(copy(calendars = writable)).defaultCalendar(choice = null)?.let { ImportTarget.Existing(it.key) }
        ?: ImportTarget.Nowhere
