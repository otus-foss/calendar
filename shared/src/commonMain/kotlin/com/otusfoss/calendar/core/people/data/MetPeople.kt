package com.otusfoss.calendar.core.people.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.recurrence
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Everyone in [events], once per event and address, with when the user met them there, at the
 * latest [now]. A series counts as one meeting.
 */
internal fun metPeople(
    events: Collection<CalendarEvent>,
    now: LocalDateTime,
): List<KnownPerson> =
    events.flatMap { event ->
        val met = event.lastHeld(now)
        event.participants.values
            .mapNotNull { participant ->
                participant.email?.let { KnownPerson(it, participant.name, meetings = 1, lastMet = met) }
            }.distinctBy { it.email.lowercase() }
    }

/** A series that still runs was held lately, however long ago it began. */
private fun CalendarEvent.lastHeld(now: LocalDateTime): LocalDateTime? {
    val start = (json["start"] as? JsonPrimitive)?.contentOrNull?.let(LocalDateTime.Formats.ISO::parseOrNull)
    val rule = recurrence.takeIf { isRecurring && it?.count == null }
    val last = if (rule == null) start else rule.until ?: now
    return last?.let { minOf(it, now) }
}
