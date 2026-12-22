package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDateTime

/** Where an edit took an occurrence, and when it then starts. */
internal data class MovedOccurrence(
    val to: OccurrenceKey,
    val start: LocalDateTime,
)

/**
 * The keys edits of this process replaced. A new time for a whole series renames its occurrences,
 * and "this and future" or another account makes a new event, so a page that holds the old key
 * follows it here.
 */
internal class EventMoves {
    private val moved = MutableStateFlow<Map<OccurrenceKey, MovedOccurrence>>(emptyMap())
    val all: StateFlow<Map<OccurrenceKey, MovedOccurrence>> = moved.asStateFlow()

    fun record(
        from: OccurrenceKey,
        to: MovedOccurrence,
    ) {
        if (from == to.to) return
        moved.update { all -> all.mapValues { if (it.value.to == from) to else it.value } + (from to to) }
    }
}

/**
 * The occurrence [key] stands for now. It follows an edit only while the edit holds, so a refused
 * one leads back to the old key.
 */
internal fun EventSnapshot.follow(
    key: OccurrenceKey,
    moved: Map<OccurrenceKey, MovedOccurrence>,
): EventDetails? =
    moved[key]?.let { move -> details(move.to)?.takeIf { it.occurrence.time.start == move.start } }
        ?: details(key)
