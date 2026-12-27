package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.after
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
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

/**
 * Whether a series was ended since [key] was read from it, and the date [key] names went with it. Only
 * the first date stays, as a single event.
 */
internal fun CalendarEvent.endedWithout(key: OccurrenceKey): Boolean {
    val id = key.recurrenceId ?: return false
    return !isRecurring && LocalDateTime.Formats.ISO.parseOrNull(id) != json.localStart()
}

/** Whether it became a series since [key] was read, so nobody was asked which dates a change is for. */
internal fun CalendarEvent.becameSeriesAfter(key: OccurrenceKey): Boolean = isRecurring && key.recurrenceId == null

/**
 * The occurrence that starts at [start] on a clock in [zone]; null when none does. Of several it is the
 * one [id] names, since a date can be moved onto another.
 */
internal fun CalendarEvent.occurrenceAt(
    start: LocalDateTime,
    id: LocalDateTime?,
    zone: TimeZone,
): EventOccurrence? {
    val there = around(start.date, zone).filter { it.start == start }
    return there.firstOrNull { it.recurrenceId == id } ?: there.firstOrNull()
}

/** The occurrence whose id names [day]; a single event counts when it starts then. */
internal fun CalendarEvent.occurrenceOn(
    day: LocalDate,
    zone: TimeZone,
): EventOccurrence? =
    if (isRecurring) {
        around(day, zone).firstOrNull { it.recurrenceId?.date == day }
    } else {
        occurrence(null, zone).takeIf { json.localStart()?.date == day }
    }

private fun CalendarEvent.around(
    day: LocalDate,
    zone: TimeZone,
): List<EventOccurrence> = occurrences(day.plusDays(-ZONE_DAYS), day.plusDays(ZONE_DAYS), zone)

private fun CalendarEvent.firstOccurrence(zone: TimeZone): EventOccurrence? =
    span()?.let { occurrences(it.first.plusDays(-ZONE_DAYS), it.first.plusDays(FIRST_WITHIN), zone).firstOrNull() }

/** The id of this date once its series, which started at [from], starts at [to]. */
internal fun LocalDateTime.movedAlong(
    from: LocalDateTime,
    to: LocalDateTime,
): LocalDateTime = after(to.toInstant(TimeZone.UTC) - from.toInstant(TimeZone.UTC))

/** The start an event, or an override of one, is written with. */
internal fun JsonObject.localStart(): LocalDateTime? =
    (this["start"] as? JsonPrimitive)?.content?.let(LocalDateTime.Formats.ISO::parseOrNull)

// The longest a series can take to show its first occurrence: a leap day each four years, and a margin.
private const val FIRST_WITHIN = 1500
