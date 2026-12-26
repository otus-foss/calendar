package com.otusfoss.calendar.feature.exports

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.feature.exports.data.DeviceCalendarExporter
import com.otusfoss.calendar.feature.exports.domain.ExportedFileType
import com.otusfoss.calendar.feature.imports.data.readFiles
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** What the app exports, its own import reads again. */
class ExportRoundTripTest {
    private val device = TestDevice()
    private val account = device.alex.accounts.getValue("a")

    private val series =
        Json
            .parseToJsonElement(
                """{"recurrenceRule": {"frequency": "daily"}, "timeZone": "Europe/Zurich", "recurrenceOverrides": {
                "2026-03-04T10:00:00": {"title": "Moved"}, "2026-03-05T10:00:00": {"excluded": true}}}""",
            ).jsonObject

    @Test
    fun severalCalendarsComeBackFromTheirArchive() =
        runTest {
            account.addCalendar("Work: late; shift", "work")
            account.addCalendar("Work: late; shift", "other")
            account.putEvent(event("Tea", uid = "tea, 1;\\n"))
            account.putEvent(JsonObject(event("Yoga") + series))
            account.putEvent(event("Standup\nEND:VEVENT\nBEGIN:VEVENT", calendar = "work"))
            val devices = start(device).also { it.sync.refresh() }
            val keys = listOf(ALEX_HOME, CalendarKey(ALEX_ACCOUNT, "work"), CalendarKey(ALEX_ACCOUNT, "other"))

            val export = assertNotNull(DeviceCalendarExporter(devices, work = EmptyCoroutineContext).export(keys))
            val read = readFiles(listOf(PickedFile(export.file.name, export.file.bytes)))

            assertEquals(ExportedFileType.Archive, export.file.type)
            assertEquals(3, export.events)
            assertEquals(emptyList(), read.unreadable)
            assertEquals(listOf("Home", "Work: late; shift", "Work: late; shift"), read.calendars.map { it.name })
            val uids = read.calendars.map { calendar -> calendar.events.map { it.uid }.toSet() }
            assertEquals(
                listOf(setOf("tea, 1;\\n", "uid-Yoga"), setOf("uid-Standup\nEND:VEVENT\nBEGIN:VEVENT"), emptySet()),
                uids,
            )
        }
}
