package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.json.types.patchTokens
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * This object with the PatchObject [patch] applied (RFC 8620, section 5.3): each key is a path,
 * with `~1` for `/` and `~0` for `~`, and a null value removes what it names. A path whose parent
 * is missing changes nothing, since a server refuses such a patch.
 */
internal fun JsonObject.patched(patch: JsonObject): JsonObject =
    patch.entries.fold(this) { result, (path, value) -> result.patchedAt(patchTokens(path), value) }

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
