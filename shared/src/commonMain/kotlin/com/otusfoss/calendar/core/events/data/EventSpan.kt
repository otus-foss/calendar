package com.otusfoss.calendar.core.events.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.EventPeriod
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.recurrence
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The days an event can touch in any zone; [last] is null for a series whose end is not known. */
internal data class EventSpan(
    val first: LocalDate,
    val last: LocalDate?,
) {
    fun canTouch(days: LocalDateRange): Boolean =
        first <= days.endInclusive.plusDays(ZONE_DAYS) && (last == null || last >= days.start.plusDays(-ZONE_DAYS))
}

/** A cheap bound on when this stored event happens, so only those near a range are expanded. */
internal fun CalendarEvent.span(): EventSpan? =
    period(TimeZone.UTC)?.let { base ->
        if (isRecurring) seriesSpan(base) else EventSpan(base.start.date, base.end.date)
    }

private fun CalendarEvent.seriesSpan(base: EventPeriod): EventSpan {
    val rule = recurrence
    val length = base.start.date.daysUntil(base.end.date)
    val until = listOfNotNull(rule?.until?.date?.plusDays(length))
    val dates = overrideDays(length) + base.start.date + base.end.date + until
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

internal fun CalendarEvent.overrides(): Map<String, JsonObject> =
    (json["recurrenceOverrides"] as? JsonObject)
        .orEmpty()
        .mapNotNull { (key, value) -> (value as? JsonObject)?.let { key to it } }
        .filterNot { (key) -> key.isPastAnyDate() }
        .toMap()

/** Whether this names a date so far off that a day more is past what a date can hold. */
private fun String.isPastAnyDate(): Boolean =
    LocalDateTime.Formats.ISO
        .parseOrNull(this)
        ?.let { it.year !in 0..LAST_YEAR } == true

internal fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

private const val LAST_YEAR = 9999

// Two zones are at most 26 hours apart, so a day moves by two dates at most.
internal const val ZONE_DAYS = 2
