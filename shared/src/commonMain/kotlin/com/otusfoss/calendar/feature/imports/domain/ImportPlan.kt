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

    /** What the user chose is gone, so the import waits for another choice. */
    data object Unset : ImportTarget
}

/** What an import into one account does with [file]: its [fresh] events go to [target]. */
data class PlannedFile(
    val file: CalendarFile,
    /** The events the account does not have yet. */
    val fresh: List<FileEvent>,
    val target: ImportTarget,
) {
    val alreadyHere: Int get() = file.events.size - fresh.size
    val imports: Boolean get() = target != ImportTarget.Nowhere && target != ImportTarget.Unset
}

/** Where the account can take events from a file, in the order to offer it. */
val CalendarAccount.importTargets: List<ImportTarget>
    get() =
        listOfNotNull(ImportTarget.NewCalendar.takeIf { mayCreateCalendar }) +
            writable.map { ImportTarget.Existing(it.key) }

/** Whether something goes in, and no file waits for another choice. */
val List<PlannedFile>.ready: Boolean get() = any { it.imports } && none { it.target == ImportTarget.Unset }

/**
 * The import of [files] into [account], which already has the events [known]; without an account
 * every file waits for one. A file goes where the user [picked] while the account offers that, else
 * into a new calendar. When the account itself no longer has the picked calendar, or takes no new one
 * after the user picked that, the user picks again.
 * One without anything new goes nowhere, so importing it again leaves no empty calendar.
 */
fun plannedImport(
    files: List<CalendarFile>,
    account: CalendarAccount?,
    known: Set<String>,
    picked: Map<CalendarFile, ImportTarget>,
): List<PlannedFile> {
    if (account == null) return files.map { PlannedFile(it, it.events, ImportTarget.Unset) }
    return files.map { file ->
        val fresh = file.events.filterNot { it.uid in known }
        PlannedFile(file, fresh, if (fresh.isEmpty()) ImportTarget.Nowhere else account.target(picked[file]))
    }
}

private fun CalendarAccount.target(picked: ImportTarget?): ImportTarget =
    when {
        picked == ImportTarget.Nowhere || picked in importTargets -> requireNotNull(picked)
        picked == ImportTarget.NewCalendar -> ImportTarget.Unset
        picked is ImportTarget.Existing && picked.calendar.account == key -> ImportTarget.Unset
        mayCreateCalendar -> ImportTarget.NewCalendar
        else -> usualCalendar()
    }

private fun CalendarAccount.usualCalendar(): ImportTarget =
    listOf(copy(calendars = writable)).defaultCalendar(choice = null)?.let { ImportTarget.Existing(it.key) }
        ?: ImportTarget.Nowhere
