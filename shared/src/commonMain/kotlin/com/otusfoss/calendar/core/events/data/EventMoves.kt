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

/** One edit: the occurrence [from] it changed, and where [to] it took it. */
internal data class Move(
    val from: OccurrenceKey,
    val to: MovedOccurrence,
)

/**
 * The edits of this process, the oldest first. A new time for a whole series renames its
 * occurrences, and "this and future" or another account makes a new event, so a page that holds an
 * old key follows them from there.
 */
internal class EventMoves {
    private val made = MutableStateFlow<List<Move>>(emptyList())
    val all: StateFlow<List<Move>> = made.asStateFlow()

    /** [from] is the key the edit changed, which may be one that an earlier edit gave. */
    fun record(
        from: OccurrenceKey,
        to: MovedOccurrence,
    ) = made.update { it + Move(from, to) }

    /** Lets [key] name what has it now, and no longer what an edit took away from it. */
    fun forget(key: OccurrenceKey) = made.update { moves -> moves.filterNot { it.from == key } }
}

/**
 * The occurrence [key] stands for now: where the latest edit that still holds took it. A refused
 * edit does not hold, which leads back to where the one before it did.
 */
internal fun EventSnapshot.follow(
    key: OccurrenceKey,
    moves: List<Move>,
): EventDetails? =
    moves
        .since(key)
        .asReversed()
        .firstNotNullOfOrNull { moved -> details(moved.to)?.takeIf { it.occurrence.time.start == moved.start } }
        ?: details(key)

/** Where the edits of [key], and of what they made of it, took it, the oldest first. */
private fun List<Move>.since(key: OccurrenceKey): List<MovedOccurrence> {
    val reached = mutableSetOf(key)
    return mapNotNull { move -> move.to.takeIf { move.from in reached }?.also { reached += it.to } }
}
