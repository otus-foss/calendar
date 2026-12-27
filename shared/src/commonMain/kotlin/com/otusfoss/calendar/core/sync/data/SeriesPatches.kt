package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.json.types.patchPath
import com.otusfoss.core.json.types.patchTokens
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val DATES = "recurrenceOverrides"
private const val START = "start"
private const val RULE = "recurrenceRule"

/** The path length of all that one date of a series changes: the map's name and the date. */
internal const val WHOLE_DATE = 2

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
 * changed the series after this was made. A date that was cancelled stays cancelled, so does one the
 * series no longer has, and one that was changed keeps what this says nothing of. Null when nothing is
 * left to do for the user: it was only about such dates, or it moves the series, and with it dates that
 * others changed since.
 */
internal fun ChangeAction.Update.onto(now: JsonObject): JsonObject? {
    val known = datesBefore ?: return patch
    val dates = now.dates()
    val cancelled = dates.keys.filterTo(HashSet()) { isCancelled(dates[it]) && !isCancelled(known[it]) }
    val entries = patch.byDate()
    // A change of the start or the rule writes dates the series does not have yet.
    if (START !in patch && RULE !in patch) {
        cancelled += entries.mapNotNull { it.date }.filterNot { CalendarEvent(now).hasDate(it) }
    }
    val (lost, kept) = entries.partition { it.date in cancelled && !isCancelled(it.value) }
    val fitted = JsonObject(kept.associate { it.key to it.over(dates[it.date], known[it.date]) }).fittedTo(now)
    // A move writes every date anew, as this device knew it.
    val movesChanged = START in patch && now.changedDates(known)
    val nothingLeft = fitted.isEmpty() && (lost + kept).any { it.value !is JsonNull }
    return fitted.takeUnless { movesChanged || nothingLeft }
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
