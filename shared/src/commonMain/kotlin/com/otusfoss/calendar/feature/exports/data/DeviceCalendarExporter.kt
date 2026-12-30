package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.calendars.data.calendar
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.sync.data.CopyState
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.shownCalendars
import com.otusfoss.calendar.core.sync.data.shownEvents
import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.exports.domain.CalendarExport
import com.otusfoss.calendar.feature.exports.domain.CalendarExporter
import com.otusfoss.calendar.feature.exports.domain.ExportedFile
import com.otusfoss.calendar.feature.exports.domain.ExportedFileType
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** Exports calendars as the app shows them, with the changes that still wait for their server. */
class DeviceCalendarExporter(
    private val devices: DeviceCalendars,
    private val clock: DeviceClock = DeviceClock(),
    private val work: CoroutineContext = CpuScheduler.shared.on(WorkPriority.High),
) : CalendarExporter {
    override suspend fun export(calendars: List<CalendarKey>): CalendarExport? =
        withContext(work) {
            val copy = devices.wholeCopyOf(calendars.mapTo(HashSet()) { it.account })
            val chosen = copy?.contentOf(calendars).orEmpty()
            // One that is gone would be missing in the file without a word.
            chosen
                .takeIf { it.isNotEmpty() && it.size == calendars.size }
                ?.let { found -> CalendarExport(file(found), found.sumOf { it.events.size }) }
        }

    private fun file(calendars: List<CalendarContent>): ExportedFile {
        val now = clock.clock.now()
        val texts = calendars.map { calendarFileText(it.calendar, it.events, ExportContext(it.all, it.address, now)) }
        val files = fileNames(calendars.map { it.calendar.name }).zip(texts.map { it.encodeToByteArray() })
        val (name, bytes) = files.singleOrNull() ?: return archive(files)
        return ExportedFile(name, ExportedFileType.Calendar, bytes)
    }

    private fun archive(files: List<Pair<String, ByteArray>>) =
        ExportedFile(ARCHIVE_NAME, ExportedFileType.Archive, zipArchive(files, clock.now()))

    private companion object {
        const val ARCHIVE_NAME = "Otus calendars.zip"
    }
}

/** A calendar with its events, and what its account adds to them. */
private class CalendarContent(
    val calendar: Calendar,
    val events: List<CalendarEvent>,
    /** Every calendar of the account. */
    val all: List<Calendar>,
    val address: String?,
)

private fun CopyState.contentOf(calendars: List<CalendarKey>): List<CalendarContent> {
    val siblings = shownCalendars().entries.groupBy({ it.key.account }, { it.value.calendar() })
    val events = shownEvents().entries.groupBy({ it.key.account }, { it.value })
    return calendars.mapNotNull { key ->
        val all = siblings[key.account].orEmpty().filterNotNull()
        val calendar = all.firstOrNull { it.id == key.id } ?: return@mapNotNull null
        val own = events[key.account].orEmpty().filter { key.id in it.calendarIds && it.hasStart }
        // The same calendar gives the same file, whatever order the device keeps its events in.
        val sorted = own.sortedWith(compareBy({ it.json.text("start") }, { it.uid }, { it.recurrenceId }))
        CalendarContent(calendar, sorted, all, accounts[key.account]?.addresses?.firstOrNull())
    }
}

/** An event without a readable start shows nowhere, and iCalendar has no place for it. */
private val CalendarEvent.hasStart: Boolean get() = json.text("start")?.toTimeOrNull() != null
