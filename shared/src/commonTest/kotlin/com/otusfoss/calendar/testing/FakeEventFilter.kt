package com.otusfoss.calendar.testing

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Whether an event matches the `uid`, `after`, and `before` of a `CalendarEvent/query` [filter]. A
 * series matches from its start on, and an event is taken for one that ends as it starts.
 */
internal fun JsonObject.matches(filter: Map<String, JsonElement>): Boolean {
    val start = get("start")?.jsonPrimitive?.content.orEmpty()
    val after = filter["after"]?.jsonPrimitive?.content
    val before = filter["before"]?.jsonPrimitive?.content
    return (filter["uid"] == null || filter["uid"] == get("uid")) &&
        (after == null || start >= after || "recurrenceRule" in this) &&
        (before == null || start < before)
}
