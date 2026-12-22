package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val PARTS = 4

/** The key as one string, such as a notification's tag. [occurrenceKeyOf] reads it back. */
val OccurrenceKey.tag: String
    get() =
        Json.encodeToString(
            listOf(event.account.loginId, event.account.accountId, event.id, recurrenceId.orEmpty()),
        )

/** The key that [tag] names; null when it names none. */
fun occurrenceKeyOf(tag: String): OccurrenceKey? {
    val parts = decoded(tag)?.takeIf { it.size == PARTS }?.iterator() ?: return null
    val event = EventKey(AccountKey(parts.next(), parts.next()), parts.next())
    return OccurrenceKey(event, parts.next().ifEmpty { null })
}

private fun decoded(tag: String): List<String>? =
    try {
        Json.decodeFromString<List<String>>(tag)
    } catch (_: SerializationException) {
        null
    }
