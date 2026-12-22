package com.otusfoss.calendar.core.events.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import com.otusfoss.core.jmap.calendars.recurrence.recurrence
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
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
    if (!isRecurring) return period(zone)?.let { EventOccurrence(null, this, it.start, it.end) }
    val id = recurrenceId?.let(LocalDateTime.Formats.ISO::parseOrNull) ?: return firstOccurrence(zone)
    // An override can move it far from the day its id names.
    val moved = overrides().entries.firstOrNull { LocalDateTime.Formats.ISO.parseOrNull(it.key) == id }
    val day = moved?.value?.let { it.localStart()?.date } ?: id.date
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

/** The days an event can touch in any zone; [last] is null for a series whose end is not known. */
internal data class EventSpan(
    val first: LocalDate,
    val last: LocalDate?,
) {
    fun canTouch(days: LocalDateRange): Boolean =
        first <= days.endInclusive.plusDays(ZONE_DAYS) && (last == null || last >= days.start.minusDays(ZONE_DAYS))
}

/** A cheap bound on when this stored event happens, so only those near a range are expanded. */
internal fun CalendarEvent.span(): EventSpan? {
    val base = period(TimeZone.UTC) ?: return null
    if (!isRecurring) return EventSpan(base.start.date, base.end.date)
    val rule = recurrence
    val length = base.start.date.daysUntil(base.end.date)
    val dates =
        overrideDays(length) + base.start.date + base.end.date + listOfNotNull(rule?.until?.date?.plusDays(length))
    // A rule that counts, or never ends, has no last day to read off it.
    return EventSpan(dates.min(), dates.max().takeUnless { rule != null && rule.until == null })
}

/** The days of the occurrences that overrides add, change, or move. */
private fun CalendarEvent.overrideDays(length: Int): List<LocalDate> =
    overrides().flatMap { (key, patch) ->
        val id = LocalDateTime.Formats.ISO.parseOrNull(key) ?: return@flatMap emptyList()
        if ("start" !in patch && "duration" !in patch) return@flatMap listOf(id.date, id.date.plusDays(length))
        val moved = CalendarEvent(JsonObject(json - "recurrenceRule" + ("start" to JsonPrimitive(key)) + patch))
        val period = moved.period(TimeZone.UTC)
        listOfNotNull(id.date, period?.start?.date, period?.end?.date)
    }

private fun CalendarEvent.overrides(): Map<String, JsonObject> =
    (json["recurrenceOverrides"] as? JsonObject)
        .orEmpty()
        .mapNotNull { (key, value) -> (value as? JsonObject)?.let { key to it } }
        .toMap()

private fun JsonObject.localStart(): LocalDateTime? =
    (this["start"] as? JsonPrimitive)?.content?.let(LocalDateTime.Formats.ISO::parseOrNull)

private fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

private fun LocalDate.minusDays(days: Int): LocalDate = minus(days, DateTimeUnit.DAY)

// Two zones are at most 26 hours apart, so a day moves by two dates at most.
private const val ZONE_DAYS = 2

// The longest a series can take to show its first occurrence: a leap day each four years, and a margin.
private const val FIRST_WITHIN = 1500
