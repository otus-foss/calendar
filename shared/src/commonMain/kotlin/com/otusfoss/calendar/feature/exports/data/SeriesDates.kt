package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.patched
import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import com.otusfoss.core.jmap.calendars.recurrence.recurrence
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The dates of a series that differ from what its rule gives. */
internal class SeriesDates(
    /** Dates the rule gives that do not happen. */
    val excluded: List<LocalDateTime>,
    /** Dates the rule does not give. */
    val added: List<LocalDateTime>,
    /** The whole event on each date that changes something. */
    val changed: Map<LocalDateTime, CalendarEvent>,
)

internal fun CalendarEvent.seriesDates(): SeriesDates {
    val overrides =
        json
            .objects(OVERRIDES)
            .mapNotNull { (key, patch) -> key.toTimeOrNull()?.let { it to patch } }
            .toMap()
    val (excluded, kept) = overrides.entries.partition { it.value.flag("excluded") }
    val ruled = datesOfRule(kept.map { it.key })
    return SeriesDates(
        excluded.map { it.key }.sorted(),
        kept.filter { (date, patch) -> !ruled(date, patch) }.map { it.key }.sorted(),
        kept
            .filter { it.value.isNotEmpty() }
            .sortedBy { it.key }
            .associate { (date, patch) -> date to on(date, patch) },
    )
}

/**
 * Whether the rule itself gives a date. For a rule that Core cannot expand, a date with changes
 * counts as one of its own, and an empty patch as an added date, since it has no other use.
 */
private fun CalendarEvent.datesOfRule(dates: List<LocalDateTime>): (LocalDateTime, JsonObject) -> Boolean {
    if (json[RULE] is JsonObject && recurrence == null) return { _, patch -> patch.isNotEmpty() }
    val zone = timeZone?.let(::timeZoneOrNull) ?: TimeZone.UTC
    val series = CalendarEvent(JsonObject(json - OVERRIDES))
    val near = if (dates.isEmpty()) emptyList() else series.occurrences(dates.min().date, dates.max().date, zone)
    val given = near.mapTo(HashSet()) { it.recurrenceId }
    val start = json.text(START)?.toTimeOrNull()
    return { date, _ -> date == start || date in given }
}

/** The event as it is on [date] alone. */
private fun CalendarEvent.on(
    date: LocalDateTime,
    patch: JsonObject,
): CalendarEvent {
    val single = json - RULE - OVERRIDES + (START to JsonPrimitive(date.toString()))
    return CalendarEvent(JsonObject(single).patched(patch))
}

private const val START = "start"
private const val RULE = "recurrenceRule"
private const val OVERRIDES = "recurrenceOverrides"
