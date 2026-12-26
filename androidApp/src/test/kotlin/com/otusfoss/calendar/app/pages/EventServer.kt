package com.otusfoss.calendar.app.pages

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A JMAP server with one calendar and its events, or [withCalendar] false an account that has none
 * yet. It can lose an event elsewhere, refuse every change, or be out of reach. It answers a change
 * it takes without storing it.
 */
internal class EventServer(
    withCalendar: Boolean = true,
) {
    private val calendars = if (withCalendar) CALENDAR else ""
    private val events = ConcurrentHashMap<String, String>()
    private val destroyed = ConcurrentHashMap.newKeySet<String>()

    /** The patch of each change of an event that it took, the oldest first. */
    val patches = CopyOnWriteArrayList<JsonObject>()

    /** The host and the title of each new event that it took, the oldest first. */
    val newEvents = CopyOnWriteArrayList<Pair<String, String>>()

    @Volatile var refuses = false

    @Volatile var offline = false

    @Volatile private var state = 0

    fun add(
        id: String,
        title: String,
        repeats: Boolean = false,
        start: String = "2026-03-04T11:00:00",
        more: String = "",
    ) {
        val rule = if (repeats) """, "recurrenceRule": {"frequency": "weekly"}""" else ""
        events[id] = """{"id": "$id", "@type": "Event", "uid": "uid-$id", "title": "$title",
            "start": "$start", "duration": "PT1H", "calendarIds": {"work": true}$rule$more}"""
    }

    /** As another device deletes it. */
    fun delete(id: String) {
        events.remove(id)
        destroyed += id
        state++
    }

    val engine =
        MockEngine { request ->
            if (offline) throw IOException("No network")
            val host = request.url.host
            val body = if (request.method == HttpMethod.Get) SESSION else answer(host, request.body as TextContent)
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

    private fun answer(
        host: String,
        body: TextContent,
    ): String =
        Json
            .parseToJsonElement(body.text)
            .jsonObject
            .getValue("methodCalls")
            .jsonArray
            .joinToString(",", prefix = """{"methodResponses": [""", postfix = "]}") { call ->
                val (name, arguments, id) = call.jsonArray
                val answered = answer(host, name.jsonPrimitive.content, arguments.jsonObject)
                """[$name, $answered, $id]"""
            }

    private fun answer(
        host: String,
        method: String,
        arguments: JsonObject,
    ): String {
        val fields =
            when (method) {
                "Calendar/get" -> """"state": "0", "list": [$calendars], "notFound": []"""
                "ParticipantIdentity/get" -> """"state": "0", "list": [$IDENTITY], "notFound": []"""
                "CalendarEvent/get" -> """"state": "$state", "list": [${asked(arguments)}], "notFound": []"""
                "CalendarEvent/query" -> query(arguments)
                "CalendarEvent/changes" -> changes(arguments)
                "CalendarEvent/set" -> set(host, arguments)
                else -> """"state": "0", "list": [], "notFound": []"""
            }
        return """{"accountId": ${arguments.getValue("accountId")}, $fields}"""
    }

    private fun asked(arguments: JsonObject): String {
        val ids = arguments["ids"]?.takeUnless { it == JsonNull }?.jsonArray?.map { it.jsonPrimitive.content }
        return (ids ?: events.keys.sorted()).mapNotNull(events::get).joinToString()
    }

    private fun query(arguments: JsonObject): String {
        val position = arguments["position"]?.jsonPrimitive?.int ?: 0
        val ids =
            events.keys
                .sorted()
                .drop(position)
                .joinToString { "\"$it\"" }
        return """"queryState": "$state", "position": $position, "ids": [$ids], "canCalculateChanges": false"""
    }

    private fun changes(arguments: JsonObject): String {
        val since = arguments.getValue("sinceState")
        val gone = destroyed.joinToString { "\"$it\"" }
        return """"oldState": $since, "newState": "$state", "hasMoreChanges": false,
            "created": [], "updated": [], "destroyed": [$gone]"""
    }

    /** Takes every change, or none while [refuses]. */
    private fun set(
        host: String,
        arguments: JsonObject,
    ): String {
        val created = arguments["create"]?.jsonObject?.keys.orEmpty()
        val updates = arguments["update"]?.jsonObject.orEmpty()
        val updated = updates.keys
        if (!refuses) {
            patches += updates.values.map { it.jsonObject }
            newEvents +=
                arguments["create"]
                    ?.jsonObject
                    ?.values
                    .orEmpty()
                    .map { host to it.title() }
        }
        val refused = JsonObject(mapOf("type" to JsonPrimitive("forbidden")))
        val answer =
            buildJsonObject {
                put("oldState", JsonPrimitive("$state"))
                put("newState", JsonPrimitive("$state"))
                if (refuses) {
                    put("notCreated", JsonObject(created.associateWith { refused }))
                    put("notUpdated", JsonObject(updated.associateWith { refused }))
                } else {
                    val made = created.associateWith { JsonObject(mapOf("id" to JsonPrimitive("made-$it"))) }
                    put("created", JsonObject(made))
                    put("updated", JsonObject(updated.associateWith { JsonNull }))
                }
            }
        return answer.toString().removeSurrounding("{", "}")
    }
}

private fun JsonElement.title() =
    jsonObject
        .getValue("title")
        .jsonPrimitive.content

private const val CALENDARS = "urn:ietf:params:jmap:calendars"

private const val SESSION = """{"capabilities": {"urn:ietf:params:jmap:core": {}, "$CALENDARS": {}},
    "accounts": {"c1": {"name": "Studio", "accountCapabilities": {"$CALENDARS": {"mayCreateCalendar": true}}}},
    "primaryAccounts": {"$CALENDARS": "c1"}, "username": "alex@studio.test", "apiUrl": "/jmap/"}"""

private const val IDENTITY = """{"id": "me", "name": "Alex Weber",
    "calendarAddress": "mailto:alex@studio.test", "isDefault": true}"""

private const val CALENDAR = """{"id": "work", "name": "Work", "isSubscribed": true, "isVisible": true,
    "isDefault": true, "myRights": {"mayReadItems": true, "mayWriteAll": true, "mayRSVP": true, "mayDelete": true}}"""
