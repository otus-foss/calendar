package com.otusfoss.calendar.testing

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The mails of a [FakeAccount], each of which may bring one of the calendar files in [files]. */
class FakeMail(
    private val files: FakeCalendarFiles,
) {
    val mails = LinkedHashMap<String, JsonObject>()
    val history = FakeHistory { it in mails }

    /** Its mailboxes, whose ids are their roles. */
    val mailboxes =
        listOf("inbox", "junk", "trash", "archive").associateWith {
            JsonObject(mapOf("id" to JsonPrimitive(it), "role" to JsonPrimitive(it)))
        }

    private var made = 0

    /** A mail from [from] with a file that holds [events], and its id. */
    fun receive(
        vararg events: JsonObject,
        from: String,
        mailbox: String = "inbox",
        at: String = "2026-03-01T09:00:00Z",
        type: String = "text/calendar",
        size: Int = 2_000,
    ): String {
        val id = "m${++made}"
        mails[id] =
            buildJsonObject {
                put("id", JsonPrimitive(id))
                put("receivedAt", JsonPrimitive(at))
                put("mailboxIds", mailboxIds(mailbox))
                put("from", JsonArray(listOf(JsonObject(mapOf("email" to JsonPrimitive(from))))))
                val file = mapOf("blobId" to JsonPrimitive(files.add(events.toList())), "type" to JsonPrimitive(type))
                put("attachments", JsonArray(listOf(JsonObject(file + ("size" to JsonPrimitive(size))))))
            }
        history.record(id, created = true)
        return id
    }

    fun move(
        id: String,
        mailbox: String,
    ) {
        mails[id] = JsonObject(mails.getValue(id) + ("mailboxIds" to mailboxIds(mailbox)))
        history.record(id, created = false)
    }

    fun delete(id: String) {
        mails.remove(id)
        history.record(id, created = false)
    }

    /** Answers `Email/query` for the mails that arrived after the filter's time, in the order asked for. */
    fun query(arguments: JsonObject): JsonObject {
        val after =
            arguments
                .getValue("filter")
                .jsonObject
                .getValue("after")
                .jsonPrimitive.content
        val oldestFirst = compareBy<Map.Entry<String, JsonObject>> { it.received() }
        val ids =
            mails.entries
                .filter { it.received() >= after }
                .sortedWith(if (arguments.ascending()) oldestFirst else oldestFirst.reversed())
                .map { JsonPrimitive(it.key) }
                .drop(arguments["position"]?.jsonPrimitive?.int ?: 0)
                .take(arguments.getValue("limit").jsonPrimitive.int)
        return buildJsonObject {
            put("queryState", JsonPrimitive("s${history.state}"))
            put("ids", JsonArray(ids))
            put("position", JsonPrimitive(0))
        }
    }

    /** JMAP sorts upwards unless the query says otherwise. */
    private fun JsonObject.ascending() =
        get("sort")
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("isAscending")
            ?.jsonPrimitive
            ?.boolean ?: true

    private fun Map.Entry<String, JsonObject>.received() = value.getValue("receivedAt").jsonPrimitive.content

    private fun mailboxIds(mailbox: String) = JsonObject(mapOf(mailbox to JsonPrimitive(true)))
}

/** [event] as `CalendarEvent/parse` gives it from the file of a mail that asks for an answer or, by [method], more. */
fun mailed(
    event: JsonObject,
    uid: String = "u1",
    method: String = "request",
    sequence: Int = 0,
    updated: String = "2026-03-01T08:00:00Z",
): JsonObject =
    JsonObject(
        event +
            mapOf(
                "uid" to JsonPrimitive(uid),
                "method" to JsonPrimitive(method),
                "sequence" to JsonPrimitive(sequence),
                "updated" to JsonPrimitive(updated),
                "id" to JsonNull,
                "calendarIds" to JsonNull,
            ),
    )
