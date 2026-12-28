package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.calendars.EventParticipant
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.json.types.patchTokens
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The path length of all of one participant: `participants` and the key. */
private const val WHOLE_PERSON = 2

/** The address of each participant of this event that [patch] writes into, by their key. */
internal fun JsonObject.peopleWrittenBy(patch: JsonObject): Map<String, String> =
    patch.entries
        .flatMap { (path, value) -> participantsWritten(patchTokens(path), value) }
        .mapNotNull { key -> addressOf(key)?.let { key to it } }
        .toMap()

/** Whether a key of [people] now names someone else. A participant who is gone is not someone else. */
internal fun JsonObject.givesAway(people: Map<String, String>): Boolean =
    people.any { (key, address) -> addressOf(key).let { it != null && it != address } }

private fun JsonObject.addressOf(key: String): String? {
    val participant = (this["participants"] as? JsonObject)?.get(key) as? JsonObject ?: return null
    val them = EventParticipant(participant)
    return (them.calendarAddress ?: them.email)?.bareAddress()?.lowercase()
}

/** The keys of the participants that the entry at [path] writes into, in the series or on a date. */
private fun participantsWritten(
    path: List<String>,
    value: JsonElement,
): List<String> {
    val inner = (value as? JsonObject).orEmpty()
    return when {
        path.first() == "participants" -> listOfNotNull(path.getOrNull(1).takeIf { path.size > WHOLE_PERSON })
        path.first() != DATES -> emptyList()
        path.size == 1 -> inner.values.flatMap { participantsWritten(listOf(DATES, ""), it) }
        path.size == WHOLE_DATE -> inner.flatMap { (name, given) -> participantsWritten(patchTokens(name), given) }
        else -> participantsWritten(patchTokens(path[WHOLE_DATE]), value)
    }
}
