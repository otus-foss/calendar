package com.otusfoss.calendar.testing

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** One account of a [FakeCalendarServer]: its calendars, its events, and what changed when. */
class FakeAccount(
    val id: String,
    var name: String,
    val own: Boolean = true,
    var readOnly: Boolean = false,
    var mayCreateCalendar: Boolean = true,
    var addresses: List<String> = listOf(name),
) {
    /** The user's name at each of their [addresses] that has one. */
    var names: Map<String, String> = emptyMap()

    /** The address the user organizes with; the first one when null. */
    var defaultAddress: String? = null

    val calendars = LinkedHashMap<String, JsonObject>()
    val events = LinkedHashMap<String, JsonObject>()

    /** Each event as a client last changed it, before the server shortens its dates. Guests and organizers hear this. */
    val written = mutableMapOf<String, JsonObject>()

    /** The events a get wrongly answers `notFound`, by their id and whether it asks for nothing but ids. */
    var denies: (id: String, idOnly: Boolean) -> Boolean = { _, _ -> false }

    /** The user's mail; null for an account without. */
    var mail: FakeMail? = null

    /** What changed when among the events. */
    val history = FakeHistory { it in events }
    val state: Int get() = history.state
    var forgotten: Int by history::forgotten

    private var made = 0

    fun newId(prefix: String) = "$prefix${++made}"

    /** Adds a calendar the user may read and write, and returns its id. */
    fun addCalendar(
        name: String,
        id: String = newId("c"),
        vararg properties: Pair<String, JsonElement>,
    ): String {
        calendars[id] =
            JsonObject(
                mapOf(
                    "id" to JsonPrimitive(id),
                    "name" to JsonPrimitive(name),
                    "isSubscribed" to JsonPrimitive(true),
                    "isVisible" to JsonPrimitive(true),
                    "isDefault" to JsonPrimitive(calendars.isEmpty()),
                    "myRights" to rights(mayRead = true),
                ) + properties,
            )
        return id
    }

    /** Saves [event] as a client or another device would, and returns its id. */
    fun putEvent(
        event: JsonObject,
        id: String = newId("e"),
    ): String {
        val created = id !in events
        events[id] = JsonObject(event + ("id" to JsonPrimitive(id)))
        history.record(id, created)
        return id
    }

    fun removeEvent(id: String) {
        events.remove(id)
        history.record(id, created = false)
    }

    /** The events a get with these `properties` finds. */
    fun found(properties: JsonElement?): Map<String, JsonObject> =
        events.filterKeys { !denies(it, properties == JsonArray(listOf(JsonPrimitive("id")))) }

    /** The titles of the events the account holds. */
    fun titles(): List<String> = events.values.map { it.title() }
}

/** The `myRights` of a calendar, all of them or none but free-busy. */
fun rights(mayRead: Boolean): JsonObject =
    buildJsonObject {
        listOf("mayReadItems", "mayWriteAll", "mayRSVP", "mayDelete").forEach { put(it, JsonPrimitive(mayRead)) }
    }
