package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.json.types.patchTokens
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** The path length of an entry of a map: the map's name and the entry's. */
private const val MAP_ENTRY = 2

/**
 * This object with the PatchObject [patch] applied (RFC 8620, section 5.3): each key is a path,
 * with `~1` for `/` and `~0` for `~`, and a null value removes what it names. A path whose parent
 * is missing changes nothing, since a server refuses such a patch.
 */
internal fun JsonObject.patched(patch: JsonObject): JsonObject =
    patch.entries.fold(this) { result, (path, value) -> result.patchedAt(patchTokens(path), value) }

/**
 * This patch as it applies to [target]. A path into a map that [target] does not have sets the whole
 * map, since a server refuses such a path. One further down goes, as the entry it would change is not
 * there, and so does a removal.
 */
internal fun JsonObject.fittedTo(target: JsonObject): JsonObject {
    val (fits, misses) = entries.partition { target.holdsParentOf(patchTokens(it.key)) }
    if (misses.isEmpty()) return this
    val maps =
        misses
            .map { patchTokens(it.key) to it.value }
            .filter { (path, value) -> path.size == MAP_ENTRY && value !is JsonNull }
            .groupBy({ (path, _) -> path.first() }, { (path, value) -> path.last() to value })
            .mapValues { (_, added) -> JsonObject(added.toMap()) }
    return JsonObject(fits.associate { it.key to it.value } + maps)
}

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
