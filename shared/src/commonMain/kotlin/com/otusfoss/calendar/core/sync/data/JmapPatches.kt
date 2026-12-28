package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.json.types.patchPath
import com.otusfoss.core.json.types.patchTokens
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** The links of an event to others, such as between the parts of a split series. */
private const val RELATED = "relatedTo"

/** The path length of an entry of a map: the map's name and the entry's. */
private const val MAP_ENTRY = 2

/** The path length of what one date of a series changes: its map's name, the date, and the property. */
private const val DATE_CHANGE = 3

/**
 * This object with the PatchObject [patch] applied (RFC 8620, section 5.3): each key is a path,
 * with `~1` for `/` and `~0` for `~`, and a null value removes what it names. A path whose parent
 * is missing changes nothing, since a server refuses such a patch.
 */
internal fun JsonObject.patched(patch: JsonObject): JsonObject =
    patch.entries.fold(this) { result, (path, value) -> result.patchedAt(patchTokens(path), value) }

/**
 * This patch as it applies to [target]. Paths into a map that [target] does not have set the whole
 * map, since a server refuses such a path: a property, or what one date of a series changes. A path
 * into another entry that is missing goes, as there is nothing to change, and so does a removal.
 */
internal fun JsonObject.fittedTo(target: JsonObject): JsonObject =
    fittedFrom(DATE_CHANGE, target).fittedFrom(MAP_ENTRY, target)

/**
 * [fittedTo] for the paths of [length] names and more. Where [target] has no place for them, those of
 * just that length set the map they lead into, and the longer ones go.
 */
private fun JsonObject.fittedFrom(
    length: Int,
    target: JsonObject,
): JsonObject {
    val misses = filterKeys { key -> patchTokens(key).let { it.size >= length && !target.holdsParentOf(it) } }
    val maps =
        misses
            .filter { (key, value) -> value !is JsonNull && patchTokens(key).canSetItsMap(length) }
            .entries
            .groupBy({ it.key.substringBeforeLast('/') }, { patchTokens(it.key).last() to it.value })
            .mapValues { (_, added) -> JsonObject(added.toMap()) }
    return JsonObject(this - misses.keys + maps)
}

private fun List<String>.canSetItsMap(length: Int): Boolean =
    size == length && (length == MAP_ENTRY || first() == "recurrenceOverrides")

private fun JsonObject.holdsParentOf(path: List<String>): Boolean =
    path.dropLast(1).fold(this as JsonObject?) { parent, name -> parent?.get(name) as? JsonObject } != null

private fun JsonObject.patchedAt(
    path: List<String>,
    value: JsonElement,
): JsonObject {
    val name = path.first()
    val child = this[name] as? JsonObject
    return when {
        path.size > 1 -> child?.let { JsonObject(this + (name to it.patchedAt(path.drop(1), value))) } ?: this
        value is JsonNull -> JsonObject(this - name)
        else -> JsonObject(this + (name to value))
    }
}

/** Whether this event already is as [patch] would leave it. */
internal fun JsonObject.holds(patch: JsonObject): Boolean {
    // Only the patch that split a series links it to the new one, so that link alone says it went
    // through, whatever others changed or linked since.
    val links = patch.links()
    if (links.isEmpty()) return patched(patch).untyped() == untyped()
    val now = this[RELATED] as? JsonObject
    return links.all { (id, relation) -> now?.get(id)?.untyped() == relation.untyped() }
}

/** The links to other events that this patch writes, by their id. */
private fun JsonObject.links(): Map<String, JsonElement> =
    entries
        .flatMap { (path, value) ->
            val tokens = patchTokens(path)
            when {
                tokens.first() != RELATED -> emptyList()
                tokens.size == 1 -> (value as? JsonObject).orEmpty().toList()
                else -> listOf(tokens[1] to value)
            }
        }.toMap()

/** This patch with each link to another event by its own path, so that those [now] has stay. */
internal fun JsonObject.linkByLink(now: JsonObject): JsonObject {
    val whole = this[RELATED] as? JsonObject
    if (whole == null || RELATED !in now) return this
    return JsonObject(this - RELATED + whole.mapKeys { patchPath(RELATED, it.key) })
}

/** Without any `@type`, since a server leaves out those that say nothing new. */
internal fun JsonElement.untyped(): JsonElement =
    when (this) {
        is JsonObject -> JsonObject(filterKeys { it != "@type" }.mapValues { it.value.untyped() })
        is JsonArray -> JsonArray(map { it.untyped() })
        else -> this
    }
