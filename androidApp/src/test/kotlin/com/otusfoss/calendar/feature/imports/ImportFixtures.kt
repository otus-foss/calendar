package com.otusfoss.calendar.feature.imports

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.CalendarImporter
import com.otusfoss.calendar.feature.imports.domain.FileEvent
import com.otusfoss.calendar.feature.imports.domain.FileImport
import com.otusfoss.calendar.feature.imports.domain.ImportResult

/** A calendar file called [name] with [count] events, `<name>-1` and on, in [color]. */
internal fun calendarFile(
    name: String,
    count: Int,
    color: String? = null,
) = CalendarFile(name, (1..count).map { FileEvent("$name-$it", "") }, color = color)

/** Keeps what it was asked to import, says it [saves] that many events, and answers with [result]. */
internal class FakeCalendarImporter(
    var result: ImportResult = ImportResult(),
) : CalendarImporter {
    var saves = emptyList<Int>()
    val imported = mutableListOf<Pair<AccountKey, List<FileImport>>>()

    override fun knownUids(account: AccountKey) = emptySet<String>()

    override suspend fun import(
        account: AccountKey,
        files: List<FileImport>,
        onSaved: (Int) -> Unit,
    ): ImportResult {
        imported += account to files
        saves.forEach(onSaved)
        return result
    }
}
