package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.sync.data.CREATION
import com.otusfoss.calendar.core.sync.data.CalendarAccountCalls
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.calendar.feature.imports.domain.CalendarImporter
import com.otusfoss.calendar.feature.imports.domain.FileImport
import com.otusfoss.calendar.feature.imports.domain.ImportCalendar
import com.otusfoss.calendar.feature.imports.domain.ImportResult
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.calendarPatch
import com.otusfoss.core.jmap.calendars.storableProperties
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.CoroutineContext

/**
 * Has the server read each file (`CalendarEvent/parse`) and saves what it found. A file goes in
 * parts, so neither a request nor its answer grows with the calendar.
 */
class JmapCalendarImporter(
    private val devices: DeviceCalendars,
    private val work: CoroutineContext = CpuScheduler.shared.on(WorkPriority.High),
) : CalendarImporter {
    override fun knownUids(account: AccountKey): Set<String> =
        devices.events.events.value
            .orEmpty()
            .filterKeys { it.account == account }
            .values
            .mapNotNullTo(HashSet()) { it.uid }

    override suspend fun import(
        account: AccountKey,
        files: List<FileImport>,
        onSaved: (Int) -> Unit,
    ): ImportResult =
        withContext(work) {
            val tally = ImportTally(files.sumOf { it.events.size })
            try {
                devices.withAccount(account) { calls -> files.forEach { calls.import(it, tally, onSaved) } }
            } catch (expected: JmapException.Unsupported) {
                tally.unsupported = true
            } catch (expected: JmapException) {
                // The server is out of reach or done with this app, so the rest counts as failed.
            } catch (expected: LoginStoreException) {
                // The same without the login's password.
            }
            tally.result()
        }

    private suspend fun CalendarAccountCalls.import(
        import: FileImport,
        tally: ImportTally,
        onSaved: (Int) -> Unit,
    ) {
        var calendarId = (import.into as? ImportCalendar.Existing)?.id
        import.events.chunked(minOf(setBatch, PART)).forEach { part ->
            if (tally.imported > 0) onSaved(tally.imported)
            val read = parsedOrNone(import.file.with(part)).filter { it.isWhole }
            if (read.isEmpty()) return@forEach
            val id = calendarId ?: createdCalendar(import.into) ?: return
            calendarId = id
            save(read, id, tally)
        }
    }

    /** A part the server fails on is passed over, so one odd event does not end the import. */
    private suspend fun CalendarAccountCalls.parsedOrNone(text: String): List<CalendarEvent> =
        try {
            parsedEvents(text.encodeToByteArray())
        } catch (expected: JmapException.MethodError) {
            emptyList()
        }

    private suspend fun CalendarAccountCalls.createdCalendar(calendar: ImportCalendar): String? {
        val new = calendar as? ImportCalendar.New ?: return null
        val properties =
            calendarPatch {
                name(new.name)
                color(new.color)
            }
        return setCalendars(create = properties).first.createdId(CREATION)
    }

    private suspend fun CalendarAccountCalls.save(
        events: List<CalendarEvent>,
        calendarId: String,
        tally: ImportTally,
    ) {
        val result =
            try {
                createEvents(events.map { it.importedInto(calendarId) })
            } catch (expected: JmapException.MethodError) {
                return
            }
        tally.imported += result.created.size
        tally.there += result.notCreated.values.count { UID in it.properties }
    }

    private companion object {
        /** Few enough that an answer stays small and a lost one costs little. */
        const val PART = 100
        const val UID = "uid"
    }
}

/** Counts what became of [total] events. */
private class ImportTally(
    private val total: Int,
) {
    var imported = 0

    /** How many the server had, though the device did not know. */
    var there = 0
    var unsupported = false

    fun result() = ImportResult(imported, (total - imported - there).coerceAtLeast(0), unsupported)
}

/** Whether it is an event with a start. A file can hold ones without, and servers save even those. */
private val CalendarEvent.isWhole: Boolean
    get() = json.text("@type") == "Event" && json.text("start") != null

/** What the file says, in [calendarId] alone. The calendar's default alerts stay out of it. */
private fun CalendarEvent.importedInto(calendarId: String): JsonObject {
    val here = JsonObject(mapOf(calendarId to JsonPrimitive(true)))
    return JsonObject(storableProperties + mapOf("calendarIds" to here, "useDefaultAlerts" to JsonPrimitive(false)))
}
