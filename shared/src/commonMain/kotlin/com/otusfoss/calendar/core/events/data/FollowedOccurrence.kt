package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.after
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.JsonObject

/**
 * The occurrence of [key] while a page is open on it. Another device can move its whole series in
 * time, or split it, which gives the date a new key that no [Move] of this app says.
 */
internal class FollowedOccurrence(
    private val key: OccurrenceKey,
) {
    private var last: OccurrenceKey? = null
    private var seriesStart: LocalDateTime? = null

    fun read(
        snapshot: EventSnapshot,
        moves: List<Move>,
    ): EventDetails? {
        val found = snapshot.follow(key, moves) ?: last?.let { snapshot.renamed(it, seriesStart) } ?: return null
        last = found.occurrence.key
        seriesStart = snapshot.events[found.occurrence.key.event]?.json?.localStart()
        return found
    }
}

/** The date of [key] after its series, which started at [oldStart], got a new start or was split. */
private fun EventSnapshot.renamed(
    key: OccurrenceKey,
    oldStart: LocalDateTime?,
): EventDetails? {
    val stored = events[key.event]
    val id = key.recurrenceId?.let(LocalDateTime.Formats.ISO::parseOrNull)
    if (stored == null || id == null) return null
    val start = stored.json.localStart()
    val shift = oldStart?.let { old -> start?.let { it.toInstant(TimeZone.UTC) - old.toInstant(TimeZone.UTC) } }
    val moved = key.copy(recurrenceId = recurrenceText(shift?.let(id::after) ?: id))
    return details(moved) ?: continued(key.event, stored, id)
}

/** The date on the day of [id] in the series that "this and future events" made of [stored]. */
private fun EventSnapshot.continued(
    event: EventKey,
    stored: CalendarEvent,
    id: LocalDateTime,
): EventDetails? {
    val next = (stored.json["relatedTo"] as? JsonObject).orEmpty().filterValues(::isNext).keys
    return events
        .filter { it.key.account == event.account && it.value.uid in next }
        .firstNotNullOfOrNull { (event, series) ->
            series.occurrenceOn(id.date, zone)?.let { details(it.keyIn(event)) }
        }
}

private fun isNext(relation: Any?): Boolean =
    ((relation as? JsonObject)?.get("relation") as? JsonObject)?.get("next") != null
