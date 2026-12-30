package com.otusfoss.calendar.testing

import com.otusfoss.calendar.core.sync.data.patched
import com.otusfoss.calendar.core.sync.data.untyped
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import com.otusfoss.core.json.types.overlappingPatchPath
import com.otusfoss.core.json.types.patchPath
import com.otusfoss.core.json.types.patchTokens
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val OVERRIDES = "recurrenceOverrides"
private val excluded = JsonObject(mapOf("excluded" to JsonPrimitive(true)))

/**
 * Whether a server accepts [patch] for this object: no path lies within another, and each leads to a
 * place the object has (RFC 8620, section 5.3).
 */
internal fun JsonObject.takes(patch: JsonObject): Boolean =
    overlappingPatchPath(patch.keys) == null &&
        patch.keys.all { path -> valueAt(patchTokens(path).dropLast(1)) is JsonObject }

/**
 * This event as Stalwart stores it. A date of a series keeps what differs from the series, as deep as
 * both have the same objects. A date of the rule goes when nothing does, and the property goes with
 * its last date. Null when a date changes something that the series does not have.
 */
internal fun JsonObject.asStored(): JsonObject? {
    val dates = (this[OVERRIDES] as? JsonObject)?.mapValues { it.value.jsonObject } ?: return this
    val series = JsonObject(this - OVERRIDES)
    if (dates.values.any { !series.takes(it) }) return null
    val kept =
        dates
            .mapValues { (date, changes) -> series.changesOn(date, changes) }
            .filter { (date, changes) -> changes.isNotEmpty() || !series.repeatsOn(date) }
    return JsonObject(if (kept.isEmpty()) series else series + (OVERRIDES to JsonObject(kept)))
}

/** This event without the types that Stalwart does not give back: those of a rule and of a link. */
internal fun JsonObject.withoutTypes(): JsonObject =
    JsonObject(
        mapValues { (name, value) ->
            if (name in
                setOf("recurrenceRule", "relatedTo")
            ) {
                value.untyped()
            } else {
                value
            }
        },
    )

private fun JsonObject.changesOn(
    date: String,
    changes: JsonObject,
): JsonObject {
    if (changes["excluded"] == JsonPrimitive(true)) return excluded
    val occurrence = JsonObject(this + ("start" to JsonPrimitive(date)))
    return JsonObject(occurrence.differenceTo(occurrence.patched(changes)).toMap())
}

private fun JsonObject.differenceTo(
    other: JsonObject,
    path: String = "",
): List<Pair<String, JsonElement>> =
    (keys + other.keys).filter { this[it] != other[it] }.flatMap { key ->
        val old = this[key]
        val new = other[key]
        val at = path + patchPath(key)
        if (old is JsonObject && new is JsonObject) old.differenceTo(new, "$at/") else listOf(at to (new ?: JsonNull))
    }

private fun JsonObject.repeatsOn(date: String): Boolean {
    val time = LocalDateTime.parse(date)
    val zone = TimeZone.of(this["timeZone"]?.jsonPrimitive?.content ?: "UTC")
    return CalendarEvent(this).occurrences(time.date, time.date, zone).any { it.recurrenceId == time }
}

private fun JsonObject.valueAt(path: List<String>): JsonElement? =
    path.fold(this as JsonElement?) { at, name -> (at as? JsonObject)?.get(name) }
