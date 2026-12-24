package com.otusfoss.calendar.testing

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

    /** The data state: how many changes of events there were. */
    var state = 0
        private set

    /** `/changes` cannot go back before this state, as after the server lost its history. */
    var forgotten = 0

    private val log = mutableListOf<Entry>()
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
        record(id, created)
        return id
    }

    fun removeEvent(id: String) {
        events.remove(id)
        record(id, created = false)
    }

    /** The titles of the events the account holds. */
    fun titles(): List<String> = events.values.map { it.title() }

    /** Ids changed since [since], at most [max], and the state they lead to. */
    fun changesSince(
        since: Int,
        max: Int,
    ): FakeChanges {
        val later = log.filter { it.state > since }
        val ids = later.map { it.id }.distinct().take(max)
        val complete = ids.size == later.map { it.id }.distinct().size
        val upTo = if (complete) state else later.takeWhile { it.id in ids }.last().state
        val window = later.filter { it.state <= upTo }.groupBy { it.id }
        val present = window.filterKeys { it in events }
        return FakeChanges(
            newState = upTo,
            hasMore = !complete,
            created = present.filterValues { it.first().created }.keys.toList(),
            updated = present.filterValues { !it.first().created }.keys.toList(),
            destroyed = window.keys.filterNot { it in events },
        )
    }

    private fun record(
        id: String,
        created: Boolean,
    ) {
        state++
        log += Entry(state, id, created)
    }

    private class Entry(
        val state: Int,
        val id: String,
        val created: Boolean,
    )
}

class FakeChanges(
    val newState: Int,
    val hasMore: Boolean,
    val created: List<String>,
    val updated: List<String>,
    val destroyed: List<String>,
)

/** The `myRights` of a calendar, all of them or none but free-busy. */
fun rights(mayRead: Boolean): JsonObject =
    buildJsonObject {
        listOf("mayReadItems", "mayWriteAll", "mayRSVP", "mayDelete").forEach { put(it, JsonPrimitive(mayRead)) }
    }
