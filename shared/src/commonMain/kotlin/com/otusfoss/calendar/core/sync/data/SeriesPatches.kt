package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.calendars.EventParticipant
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.json.types.patchPath
import com.otusfoss.core.json.types.patchTokens
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val DATES = "recurrenceOverrides"
private const val START = "start"

/** The path length of all that one date of a series changes: the map's name and the date. */
private const val WHOLE_DATE = 2

/** The path length of all of one participant: `participants` and the key. */
private const val WHOLE_PERSON = 2

/**
 * What the dates of this series change, for a [patch] that writes to them or moves them. Null for any
 * other patch, and for an event that does not repeat.
 */
internal fun JsonObject.datesBefore(patch: JsonObject): JsonObject? {
    val concerned = patch.keys.any { patchTokens(it).first() == DATES } || START in patch
    val repeats = "recurrenceRule" in this || DATES in this
    return if (concerned && repeats) dates() else null
}

/**
 * This change as it applies to [now], the event as its server has it, since other devices may have
 * changed the series after this was made. A date that was cancelled stays cancelled, and one that was
 * changed keeps what this says nothing of. Null when nothing is left to do for the user: it was only
 * about cancelled dates, or it moves the series, and with it dates that this device did not know.
 */
internal fun ChangeAction.Update.onto(now: JsonObject): JsonObject? {
    val known = datesBefore ?: return patch
    val dates = now.dates()
    val cancelled = dates.keys.filterTo(HashSet()) { isCancelled(dates[it]) && !isCancelled(known[it]) }
    val (lost, kept) = patch.byDate().partition { it.date in cancelled && !isCancelled(it.value) }
    val fitted = JsonObject(kept.associate { it.key to it.over(dates[it.date], known[it.date]) }).fittedTo(now)
    val movesUnknown = START in patch && (cancelled.isNotEmpty() || dates.keys.any { it !in known })
    val nothingLeft = fitted.isEmpty() && (lost + kept).any { it.value !is JsonNull }
    return fitted.takeUnless { movesUnknown || nothingLeft }
}

/**
 * Whether [now] shows this change to single dates although the server kept nothing of it, as it drops
 * an answer that equals the series'. Only a date that had another one of its own tells, since without
 * that a change that never arrived looks the same.
 */
internal fun ChangeAction.Update.foldedIntoSeries(now: JsonObject): Boolean =
    patch.isNotEmpty() &&
        patch.all { (key, value) ->
            val path = patchTokens(key)
            path.size > WHOLE_DATE && path.first() == DATES && foldedInto(now, path[1], path[WHOLE_DATE], value)
        }

private fun ChangeAction.Update.foldedInto(
    now: JsonObject,
    date: String,
    property: String,
    value: JsonElement,
): Boolean {
    val had = (datesBefore?.get(date) as? JsonObject)?.get(property) ?: return false
    val series = patchTokens(property).fold(now as JsonElement?) { at, name -> (at as? JsonObject)?.get(name) }
    return had != value && series == value && (now.dates()[date] as? JsonObject)?.get(property) == null
}

/** The address of each participant of this event that [patch] writes into, by their key. */
internal fun JsonObject.peopleWrittenBy(patch: JsonObject): Map<String, String> =
    patch.entries
        .flatMap { (path, value) -> participantsWritten(patchTokens(path), value) }
        .mapNotNull { key -> addressOf(key)?.let { key to it } }
        .toMap()

/** Whether a key of [people] now names someone else. A participant who is gone is not someone else. */
internal fun JsonObject.givesAway(people: Map<String, String>): Boolean =
    people.any { (key, address) -> addressOf(key).let { it != null && it != address } }

private fun JsonObject.addressOf(key: String): String? {
    val participant = (this["participants"] as? JsonObject)?.get(key) as? JsonObject ?: return null
    val them = EventParticipant(participant)
    return (them.calendarAddress ?: them.email)?.bareAddress()?.lowercase()
}

/** The keys of the participants that the entry at [path] writes into, in the series or on a date. */
private fun participantsWritten(
    path: List<String>,
    value: JsonElement,
): List<String> {
    val inner = (value as? JsonObject).orEmpty()
    return when {
        path.first() == "participants" -> listOfNotNull(path.getOrNull(1).takeIf { path.size > WHOLE_PERSON })
        path.first() != DATES -> emptyList()
        path.size == 1 -> inner.values.flatMap { participantsWritten(listOf(DATES, ""), it) }
        path.size == WHOLE_DATE -> inner.flatMap { (name, given) -> participantsWritten(patchTokens(name), given) }
        else -> participantsWritten(patchTokens(path[WHOLE_DATE]), value)
    }
}

/** One entry of a patch, and the [date] of the series it writes to, if any. */
private class Entry(
    val key: String,
    val value: JsonElement,
) {
    private val path = patchTokens(key)
    val date: String? = path.getOrNull(1).takeIf { path.first() == DATES }

    /** Its value, with [theirs] kept where this changes nothing of what the date had [before]. */
    fun over(
        theirs: JsonElement?,
        before: JsonElement?,
    ): JsonElement {
        val whole = date != null && path.size == WHOLE_DATE && !isCancelled(value)
        return if (whole && value is JsonObject) value.over(theirs, before) else value
    }
}

internal fun JsonObject.dates(): JsonObject = this[DATES] as? JsonObject ?: JsonObject(emptyMap())

internal fun isCancelled(date: JsonElement?): Boolean = (date as? JsonObject)?.get("excluded") == JsonPrimitive(true)

/** The entries of this patch, where one that sets every date is split into its dates. */
private fun JsonObject.byDate(): List<Entry> =
    flatMap { (key, value) ->
        val all = (value as? JsonObject)?.takeIf { key == DATES }
        all?.map { (date, changes) -> Entry(patchPath(DATES, date), changes) } ?: listOf(Entry(key, value))
    }

/** [theirs], the changes of a date, with what these change of the ones there were [before]. */
private fun JsonObject.over(
    theirs: JsonElement?,
    before: JsonElement?,
): JsonObject {
    val old = (before as? JsonObject).orEmpty()
    val changed = (old.keys + keys).filter { old[it] != this[it] }
    val paths = changed.map(::patchTokens)
    // No path of a date may lie within another one.
    val kept = (theirs as? JsonObject).orEmpty().filterKeys { key -> paths.none { it.meets(patchTokens(key)) } }
    return JsonObject(kept + filterKeys { it in changed })
}

private fun List<String>.meets(other: List<String>): Boolean = zip(other).all { (mine, theirs) -> mine == theirs }
