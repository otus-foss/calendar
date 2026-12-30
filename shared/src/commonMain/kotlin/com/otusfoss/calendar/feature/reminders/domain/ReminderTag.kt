package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.readOccurrence
import com.otusfoss.calendar.core.events.domain.saved
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val PARTS = 4

/** The key as one string, such as a notification's tag. [occurrenceKeyOf] reads it back. */
val OccurrenceKey.tag: String
    get() = Json.encodeToString(saved())

/** The key that [tag] names; null when it names none. */
fun occurrenceKeyOf(tag: String): OccurrenceKey? =
    decoded(tag)
        ?.takeIf { it.size == PARTS }
        ?.iterator()
        ?.readOccurrence()

private fun decoded(tag: String): List<String>? =
    try {
        Json.decodeFromString<List<String>>(tag)
    } catch (_: SerializationException) {
        null
    }
