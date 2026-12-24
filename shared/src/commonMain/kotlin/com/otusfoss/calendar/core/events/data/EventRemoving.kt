package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.data.EventChanges
import com.otusfoss.calendar.core.sync.data.patched
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.Frequency
import com.otusfoss.core.jmap.calendars.recurrence.endedBefore
import com.otusfoss.core.jmap.calendars.recurrence.excludedOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import com.otusfoss.core.jmap.calendars.recurrence.recurrence
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject

/**
 * Deletes what [scope] names of [key]'s event, and tells its people. An event or occurrence that is
 * gone already needs nothing. False when the event does not allow it, and nothing was deleted.
 */
internal fun EventChanges.remove(
    snapshot: EventSnapshot,
    key: OccurrenceKey,
    scope: SeriesScope,
): Boolean {
    val stored = snapshot.events[key.event]
    return when {
        stored == null || (scope != SeriesScope.All && stored.endedWithout(key)) -> true
        stored.becameSeriesAfter(key) -> false
        else -> allowedByRule { remove(stored, snapshot.zone, key, scope) }
    }
}

private fun EventChanges.remove(
    stored: CalendarEvent,
    zone: TimeZone,
    key: OccurrenceKey,
    scope: SeriesScope,
) {
    val notify = stored.hasGuests()
    val id = stored.occurrence(key.recurrenceId, zone)?.recurrenceId
    if (scope == SeriesScope.All || !stored.isRecurring) {
        delete(key.event, notify)
    } else if (id != null) {
        val patch = stored.without(id, scope)
        val end = recurrenceText(id).takeIf { scope == SeriesScope.Following }
        // Without a patch nothing of the series would be left.
        if (patch == null) delete(key.event, notify) else patch(key.event, patch, notify, end)
    }
}

/** The patch that takes the occurrence [id], or it and all after it, out of the series. */
private fun CalendarEvent.without(
    id: LocalDateTime,
    scope: SeriesScope,
): JsonObject? =
    if (scope == SeriesScope.This) {
        excludedOccurrence(id).takeUnless { CalendarEvent(json.patched(it)).isSpent() }
    } else {
        endedBefore(id)
    }

/** Whether a series with an end has no occurrence left. */
private fun CalendarEvent.isSpent(): Boolean {
    val span = span()?.takeUnless { mayHaveMore() } ?: return false
    return occurrences(span.first, span.first.plus(1, DateTimeUnit.CENTURY), TimeZone.UTC).isEmpty()
}

/**
 * Whether the series can have events that Core does not list: its rule has no end, does not read,
 * or repeats within a day, where Core lists only the first.
 */
private fun CalendarEvent.mayHaveMore(): Boolean {
    val rule = recurrence ?: return "recurrenceRule" in json
    return rule.frequency > Frequency.Daily || (rule.count == null && rule.until == null)
}
