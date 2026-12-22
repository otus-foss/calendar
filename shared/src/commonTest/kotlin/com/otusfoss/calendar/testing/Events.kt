package com.otusfoss.calendar.testing

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** An event called [title] in [calendar], with a `uid` made from the title. */
fun event(
    title: String,
    calendar: String = "home",
    uid: String = "uid-$title",
): JsonObject =
    JsonObject(
        mapOf(
            "@type" to JsonPrimitive("Event"),
            "uid" to JsonPrimitive(uid),
            "title" to JsonPrimitive(title),
            "start" to JsonPrimitive("2026-03-02T10:00:00"),
            "duration" to JsonPrimitive("PT1H"),
            "calendarIds" to JsonObject(mapOf(calendar to JsonPrimitive(true))),
        ),
    )

/** A patch that sets [title]. */
fun titled(title: String): JsonObject = patch("title" to title)

fun patch(vararg values: Pair<String, String?>): JsonObject =
    JsonObject(values.associate { (path, value) -> path to JsonPrimitive(value) })

fun JsonObject.title(): String = get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
