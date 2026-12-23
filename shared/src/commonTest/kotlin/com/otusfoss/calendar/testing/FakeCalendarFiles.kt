package com.otusfoss.calendar.testing

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** The calendar files a [FakeCalendarServer] got, which it reads as far as the tests need. */
class FakeCalendarFiles {
    val uploads = mutableListOf<String>()

    fun upload(text: String): String {
        uploads += text
        return """{"blobId": "b${uploads.size - 1}", "type": "text/calendar", "size": ${text.length}}"""
    }

    fun parse(arguments: JsonObject): JsonObject {
        val blobs = arguments.getValue("blobIds").jsonArray.map { it.jsonPrimitive.content }
        val parsed = blobs.associateWith { blob -> events(uploads[blob.drop(1).toInt()]) }
        return JsonObject(mapOf("parsed" to JsonObject(parsed)))
    }

    /** One event per `UID`. It has a start only when the file gives one, as on Stalwart. */
    private fun events(text: String): JsonElement =
        text
            .split("BEGIN:VEVENT")
            .drop(1)
            .map { it.lines() }
            .distinctBy { it.value("UID") }
            .map { lines ->
                val start = lines.value("DTSTART")?.let { "2027-01-05T10:00:00" }
                JsonObject(
                    mapOf(
                        "@type" to JsonPrimitive("Event"),
                        "uid" to JsonPrimitive(lines.value("UID")),
                        "title" to JsonPrimitive(lines.value("SUMMARY")),
                        "start" to (start?.let(::JsonPrimitive) ?: JsonNull),
                        "id" to JsonNull,
                        "calendarIds" to JsonNull,
                        "method" to JsonPrimitive("publish"),
                    ),
                )
            }.let(::JsonArray)

    private fun List<String>.value(name: String): String? =
        firstOrNull { it.startsWith("$name:") || it.startsWith("$name;") }?.substringAfter(':')
}

/** A calendar file with [events], each as [vevent] writes it. */
fun calendarText(
    vararg events: String,
    name: String? = null,
): String =
    listOfNotNull("BEGIN:VCALENDAR", "VERSION:2.0", name?.let { "X-WR-CALNAME:$it" }).joinToString("") { "$it\r\n" } +
        events.joinToString("") + "END:VCALENDAR\r\n"

fun vevent(
    uid: String?,
    title: String = "Event $uid",
    vararg more: String,
    start: String? = "20270105T100000Z",
): String =
    listOfNotNull(
        "BEGIN:VEVENT",
        uid?.let { "UID:$it" },
        "SUMMARY:$title",
        start?.let { "DTSTART:$it" },
        *more,
        "END:VEVENT",
    ).joinToString("") { "$it\r\n" }
