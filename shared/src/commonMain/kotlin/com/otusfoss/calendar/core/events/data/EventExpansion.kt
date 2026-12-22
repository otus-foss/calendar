package com.otusfoss.calendar.core.events.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The occurrence [recurrenceId] names, for someone in [zone]; null when the series no longer has it.
 * A single event is its own occurrence, also for a key from when it was a series, and a series
 * without an id gives its first.
 */
internal fun CalendarEvent.occurrence(
    recurrenceId: String?,
    zone: TimeZone,
): EventOccurrence? {
    val id = recurrenceId?.let(LocalDateTime.Formats.ISO::parseOrNull)
    return when {
        !isRecurring -> period(zone)?.let { EventOccurrence(null, this, it.start, it.end) }
        id == null -> firstOccurrence(zone)
        else -> named(id, zone)
    }
}

private fun CalendarEvent.named(
    id: LocalDateTime,
    zone: TimeZone,
): EventOccurrence? {
    // An override can move it far from the day its id names.
    val moved = overrides().entries.firstOrNull { LocalDateTime.Formats.ISO.parseOrNull(it.key) == id }
    val day = moved?.value?.localStart()?.date ?: id.date
    return around(day, zone).firstOrNull { it.recurrenceId == id }
}

/** The occurrence that starts at [start] on a clock in [zone]; null when none does. */
internal fun CalendarEvent.occurrenceAt(
    start: LocalDateTime,
    zone: TimeZone,
): EventOccurrence? = around(start.date, zone).firstOrNull { it.start == start }

private fun CalendarEvent.around(
    day: LocalDate,
    zone: TimeZone,
): List<EventOccurrence> = occurrences(day.minusDays(ZONE_DAYS), day.plusDays(ZONE_DAYS), zone)

private fun CalendarEvent.firstOccurrence(zone: TimeZone): EventOccurrence? =
    span()?.let { occurrences(it.first.minusDays(ZONE_DAYS), it.first.plusDays(FIRST_WITHIN), zone).firstOrNull() }

private fun JsonObject.localStart(): LocalDateTime? =
    (this["start"] as? JsonPrimitive)?.content?.let(LocalDateTime.Formats.ISO::parseOrNull)

private fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

private fun LocalDate.minusDays(days: Int): LocalDate = minus(days, DateTimeUnit.DAY)

// The longest a series can take to show its first occurrence: a leap day each four years, and a margin.
private const val FIRST_WITHIN = 1500
