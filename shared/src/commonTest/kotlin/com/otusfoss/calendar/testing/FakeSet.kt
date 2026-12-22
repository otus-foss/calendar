package com.otusfoss.calendar.testing

import com.otusfoss.calendar.core.sync.data.fittedTo
import com.otusfoss.calendar.core.sync.data.patched
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One `/set` against a [FakeAccount]; [refuse] names the `SetError` of an object, or none. */
internal class FakeSet(
    private val account: FakeAccount,
    private val arguments: JsonObject,
    private val refuse: (String) -> String?,
) {
    private val created = mutableMapOf<String, JsonObject>()
    private val updated = mutableListOf<String>()
    private val destroyed = mutableListOf<String>()
    private val notCreated = mutableMapOf<String, JsonObject>()
    private val notUpdated = mutableMapOf<String, JsonObject>()
    private val notDestroyed = mutableMapOf<String, JsonObject>()
    private val oldState = account.state

    private val creations = arguments["create"]?.jsonObject.orEmpty()
    private val updates = arguments["update"]?.jsonObject.orEmpty()
    private val destructions = arguments["destroy"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }

    fun events(): JsonObject {
        creations.forEach { (creation, value) ->
            val event = value.jsonObject
            val error = refuse(creation) ?: createError(event)
            if (error != null) {
                notCreated[creation] = setError(error)
            } else {
                val id = account.putEvent(JsonObject(event + ("isOrigin" to JsonPrimitive(true))))
                created[creation] = JsonObject(mapOf("id" to JsonPrimitive(id), "isOrigin" to JsonPrimitive(true)))
            }
        }
        updates.forEach { (id, patch) ->
            val event = account.events[id]
            val error = refuse(id) ?: updateError(event, patch.jsonObject)
            if (error != null) notUpdated[id] = setError(error)
            if (error == null && event != null) {
                account.putEvent(event.patched(patch.jsonObject), id)
                updated += id
            }
        }
        destructions.forEach { id ->
            val error = refuse(id) ?: "notFound".takeIf { id !in account.events }
            if (error != null) {
                notDestroyed[id] = setError(error)
            } else {
                account.removeEvent(id)
                destroyed += id
            }
        }
        return response()
    }

    fun calendars(): JsonObject {
        creations.forEach { (creation, value) ->
            val error = refuse(creation)
            if (error != null) {
                notCreated[creation] = setError(error)
            } else {
                val name =
                    value.jsonObject
                        .getValue("name")
                        .jsonPrimitive.content
                val id = account.addCalendar(name)
                created[creation] = JsonObject(mapOf("id" to JsonPrimitive(id)))
            }
        }
        updates.forEach { (id, patch) ->
            val calendar = account.calendars[id]
            val error = refuse(id) ?: "notFound".takeIf { calendar == null }
            if (error != null) notUpdated[id] = setError(error)
            if (error == null && calendar != null) {
                account.calendars[id] = calendar.patched(patch.jsonObject)
                updated += id
            }
        }
        arguments["onSuccessSetIsDefault"]?.jsonPrimitive?.content?.let(::makeDefault)
        return response()
    }

    private fun makeDefault(default: String) {
        if (default !in account.calendars || refuse(default) != null) return
        account.calendars.keys.toList().forEach { id ->
            account.calendars[id] =
                JsonObject(account.calendars.getValue(id) + ("isDefault" to JsonPrimitive(id == default)))
        }
    }

    /** What Stalwart refuses: a calendar it does not have, and a second event with one `uid`. */
    private fun createError(event: JsonObject): String? {
        val calendars = event["calendarIds"]?.jsonObject?.keys.orEmpty()
        val uid = event["uid"]
        return when {
            calendars.any { it !in account.calendars } -> "invalidProperties"
            account.events.values.any { it["uid"] == uid } -> "invalidProperties"
            else -> null
        }
    }

    /** What Stalwart refuses: an event it does not have, and a path whose parent is missing. */
    private fun updateError(
        event: JsonObject?,
        patch: JsonObject,
    ): String? =
        when {
            event == null -> "notFound"
            patch.fittedTo(event) != patch -> "invalidPatch"
            else -> null
        }

    private fun setError(type: String) = JsonObject(mapOf("type" to JsonPrimitive(type)))

    private fun response() =
        buildJsonObject {
            put("accountId", JsonPrimitive(account.id))
            put("oldState", JsonPrimitive("s$oldState"))
            put("newState", JsonPrimitive("s${account.state}"))
            put("created", JsonObject(created))
            put("updated", JsonObject(updated.associateWith { JsonNull }))
            put("destroyed", JsonArray(destroyed.map(::JsonPrimitive)))
            put("notCreated", JsonObject(notCreated))
            put("notUpdated", JsonObject(notUpdated))
            put("notDestroyed", JsonObject(notDestroyed))
        }
}
