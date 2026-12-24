package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.time.Instant

/** The events of the export tests, each as a server gives it, and the files they become. */
internal fun eventOf(json: String) =
    CalendarEvent(
        Json.parseToJsonElement("""{"@type": "Event", "calendarIds": {"work": true}, $json}""").jsonObject,
    )

internal fun calendarOf(json: String): Calendar = JmapJson.decodeFromString("""{"id": "work", $json}""")

internal val WORK = calendarOf(""""name": "Work", "color": "#3d6fe3"""")

internal fun fileOf(
    vararg events: CalendarEvent,
    calendar: Calendar = WORK,
): String {
    val context = ExportContext(listOf(calendar), "alex@cal.test", Instant.parse("2026-12-24T09:30:00Z"))
    return calendarFileText(calendar, events.toList(), context)
}

/** The file's lines, with those that are folded joined again. */
internal fun String.unfolded(): List<String> = replace("\r\n ", "").removeSuffix("\r\n").split("\r\n")

/** The lines of the events in the file, without its header and time zones. */
internal fun String.events(): List<String> = unfolded().dropWhile { it != "BEGIN:VEVENT" }.dropLast(1)

/** The file of the calendar "Work" whose time zones and events have these [lines]. */
internal fun workFile(vararg lines: String): String =
    listOf(
        "BEGIN:VCALENDAR",
        "VERSION:2.0",
        "PRODID:-//Otus//Otus Calendar//EN",
        "NAME:Work",
        "X-WR-CALNAME:Work",
        "COLOR:#3d6fe3",
        *lines.flatMap { it.trimIndent().trim().lines() }.toTypedArray(),
        "END:VCALENDAR",
    ).joinToString("") { "$it\r\n" }

/** What a file says of Zurich when it is used from 2026 on. */
internal const val ZURICH = """
    BEGIN:VTIMEZONE
    TZID:Europe/Zurich
    BEGIN:DAYLIGHT
    DTSTART:20250330T020000
    TZOFFSETFROM:+0100
    TZOFFSETTO:+0200
    RRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=-1SU
    END:DAYLIGHT
    BEGIN:STANDARD
    DTSTART:20251026T030000
    TZOFFSETFROM:+0200
    TZOFFSETTO:+0100
    RRULE:FREQ=YEARLY;BYMONTH=10;BYDAY=-1SU
    END:STANDARD
    END:VTIMEZONE"""
