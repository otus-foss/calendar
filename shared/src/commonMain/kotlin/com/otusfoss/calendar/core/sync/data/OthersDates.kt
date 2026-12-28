package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.excludedOccurrence
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Whether this series has a date the device did not know, or one of those it [known] reads otherwise by
 * now. Answers do not count, since a move asks everyone again.
 */
internal fun JsonObject.changedDates(known: JsonObject): Boolean {
    val dates = dates()

    // Compared as the dates read, since a server writes the same changes in other ways.
    fun reads(date: JsonElement?) = patched(date as? JsonObject ?: JsonObject(emptyMap())).untyped().unanswered()
    return dates.keys.any { it !in known } || known.any { (date, changes) -> reads(changes) != reads(dates[date]) }
}

private fun JsonElement.unanswered(): JsonElement =
    if (this !is JsonObject) {
        this
    } else {
        JsonObject(filterKeys { it != PARTICIPATION_STATUS }.mapValues { it.value.unanswered() })
    }

internal fun CalendarEvent.hasDate(date: String): Boolean =
    try {
        // It takes only a date the series has.
        excludedOccurrence(LocalDateTime.parse(date))
        true
    } catch (expected: IllegalArgumentException) {
        false
    }

private const val PARTICIPATION_STATUS = "participationStatus"
