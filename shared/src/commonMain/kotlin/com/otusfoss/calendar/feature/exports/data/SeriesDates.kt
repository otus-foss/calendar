package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.patched
import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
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
        kept.map { it.key }.filterNot { it in ruled }.sorted(),
        kept
            .filter { it.value.isNotEmpty() }
            .sortedBy { it.key }
            .associate { (date, patch) -> date to on(date, patch) },
    )
}

/**
 * Which of [dates] the rule itself gives. Of a rule that Core cannot expand only the start is known,
 * so every other date is written as an added one, which counts once when the rule gives it too.
 */
private fun CalendarEvent.datesOfRule(dates: List<LocalDateTime>): Set<LocalDateTime> {
    val zone = timeZone?.let(::timeZoneOrNull) ?: TimeZone.UTC
    // Each date is asked for alone and without a length: expanding up to a far one would fill the memory.
    val series = CalendarEvent(JsonObject(json - OVERRIDES - DURATION))
    val given =
        dates
            .map { it.date }
            .distinct()
            .flatMap { series.occurrences(it, it, zone) }
            .mapNotNull { it.recurrenceId }
    return (given + listOfNotNull(json.text(START)?.toTimeOrNull())).toSet()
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
private const val DURATION = "duration"
