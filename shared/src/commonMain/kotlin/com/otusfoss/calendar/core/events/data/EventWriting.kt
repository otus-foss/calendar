package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.data.EventChanges

internal fun EventChanges.write(
    snapshot: EventSnapshot,
    draft: EventDraft,
    scope: SeriesScope,
    moves: EventMoves,
): Boolean = false

internal fun EventChanges.remove(
    snapshot: EventSnapshot,
    key: OccurrenceKey,
    scope: SeriesScope,
) = Unit
