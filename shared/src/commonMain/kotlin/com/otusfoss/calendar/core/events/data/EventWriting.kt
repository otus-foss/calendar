package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.domain.toDraft
import com.otusfoss.calendar.core.sync.data.EventChanges
import com.otusfoss.core.jmap.calendars.CalendarEvent

/**
 * Writes [draft] into the queue: a new event, or only what differs from the occurrence it changes.
 * False when the calendar or the event does not allow it, and nothing was written.
 */
internal fun EventChanges.write(
    snapshot: EventSnapshot,
    draft: EventDraft,
    scope: SeriesScope,
    moves: EventMoves,
): Boolean {
    val key = draft.key ?: return snapshot.writable(draft.calendar)?.let { add(snapshot, it, draft) } == true
    return change(snapshot.editOf(draft, key, scope, moves), moves)
}

private fun EventSnapshot.writable(calendar: CalendarKey): EventCalendar? =
    calendars[calendar]?.takeIf { it.shownAs.access.editEvents }

private fun EventChanges.change(
    edit: EventEdit?,
    moves: EventMoves,
): Boolean {
    if (edit == null) return false
    return allowedByRule {
        if (!edit.changesNothing) with(edit) { apply() }?.let { moves.record(edit.from, it) }
    }
}

/** The edit [draft] asks for; null when the event or its date is gone, or does not allow it. */
private fun EventSnapshot.editOf(
    draft: EventDraft,
    asked: OccurrenceKey,
    scope: SeriesScope,
    moves: EventMoves,
): EventEdit? {
    // The form may still hold the key an earlier edit replaced.
    val reading = follow(asked, moves.all.value)?.occurrence?.key?.let(::reading)
    val source = reading?.calendar?.takeIf { it.shownAs.access.editEvents }
    if (reading == null || source == null || !reading.stored.fits(asked, scope)) return null
    val shown = reading.details()
    val wanted = draft.over(shown.toDraft())
    return writable(wanted.calendar)
        ?.let { EventEdit(DraftChange(wanted, shown, reading.stored, source, it), reading, scope) }
        ?.takeIf { it.allowed }
}

/** Whether [scope] still means what it did when [key] was read. */
internal fun CalendarEvent.fits(
    key: OccurrenceKey,
    scope: SeriesScope?,
): Boolean = !becameSeriesAfter(key) && (scope == SeriesScope.All || !endedWithout(key))

/**
 * Runs [write]; false when Core cannot do it, because the series counts by a rule it does not
 * expand. It finds that out before anything is written.
 */
internal fun allowedByRule(write: () -> Unit): Boolean =
    try {
        write()
        true
    } catch (ignored: IllegalArgumentException) {
        false
    }
