package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.readOccurrence
import com.otusfoss.calendar.core.events.domain.saved
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDateTime

/** Where an edit took an occurrence, and the start its event was given. */
internal data class MovedOccurrence(
    val to: OccurrenceKey,
    val eventStart: LocalDateTime?,
)

/** One edit: the occurrence [from] it changed, and where [to] it took it. */
internal data class Move(
    val from: OccurrenceKey,
    val to: MovedOccurrence,
)

/**
 * The edits made while the app is open, the oldest first. A new time for a whole series renames its
 * occurrences, and "this and future" or another account makes a new event, so a page that holds an
 * old key follows them from there.
 */
class EventMoves {
    private val made = MutableStateFlow<List<Move>>(emptyList())
    internal val all: StateFlow<List<Move>> = made.asStateFlow()

    /** [from] is the key the edit changed, which may be one that an earlier edit gave. */
    internal fun record(
        from: OccurrenceKey,
        to: MovedOccurrence,
    ) = made.update { it + Move(from, to) }

    /** Lets [key] name what has it now, and no longer what an edit took away from it. */
    internal fun forget(key: OccurrenceKey) = made.update { moves -> moves.filterNot { it.from == key } }

    /** The edits as text, to go with the pages that the next process opens again. */
    internal fun saved(): List<String> = made.value.flatMap { it.saved() }

    /** Takes over the edits in [saved], unless this process made them and still has them. */
    internal fun restore(saved: List<String>) {
        val parts = saved.iterator()
        val moves = generateSequence { if (parts.hasNext()) parts.readMove() else null }.toList()
        made.update { it.ifEmpty { moves } }
    }
}

private fun Move.saved(): List<String> = from.saved() + to.to.saved() + to.eventStart?.toString().orEmpty()

private fun Iterator<String>.readMove(): Move =
    Move(readOccurrence(), MovedOccurrence(readOccurrence(), next().ifEmpty { null }?.let { LocalDateTime.parse(it) }))

/**
 * The occurrence [key] stands for now: where the latest edit that still holds took it. An edit holds
 * while its event has the start it gave. A refused one does not, which leads back to where the one
 * before it did.
 */
internal fun EventSnapshot.follow(
    key: OccurrenceKey,
    moves: List<Move>,
): EventDetails? {
    val reached = moves.since(key).lastOrNull { events[it.to.event]?.json?.localStart() == it.eventStart }
    return details(reached?.to ?: key)
}

/** Where the edits of [key], and of what they made of it, took it, the oldest first. */
private fun List<Move>.since(key: OccurrenceKey): List<MovedOccurrence> {
    val reached = mutableSetOf(key)
    return mapNotNull { move -> move.to.takeIf { move.from in reached }?.also { reached += it.to } }
}
