package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.events.data.Participation
import com.otusfoss.calendar.core.events.data.identityOf
import com.otusfoss.calendar.core.events.data.occurrence
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.core.jmap.calendars.edited
import com.otusfoss.core.jmap.calendars.eventPatch
import com.otusfoss.core.jmap.calendars.recurrence.patchedOccurrence
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject

/**
 * The patch that gives the answer [status] of the user, who takes part as one of [addresses]. It is
 * for the whole series, or for the occurrence [recurrenceId] alone when that one has an answer of its
 * own, which includes none yet. Null when the occurrence is gone.
 */
internal fun CalendarEvent.answered(
    recurrenceId: String?,
    addresses: List<String>,
    status: ParticipationStatus,
    zone: TimeZone,
): JsonObject? {
    val asked = occurrence(recurrenceId, zone) ?: return null
    val id = asked.recurrenceId
    val answersAlone = asked.event.answerOf(addresses) != answerOf(addresses)
    return if (id != null && answersAlone) {
        patchedOccurrence(id, asked.event.answering(addresses, status))
    } else {
        answering(addresses, status)
    }
}

private fun CalendarEvent.answerOf(addresses: List<String>): String? =
    Participation(this, addresses).mine?.participationStatus

private fun CalendarEvent.answering(
    addresses: List<String>,
    status: ParticipationStatus,
): JsonObject = eventPatch(this, edited { answer(addresses.map { identityOf(it) }, status) })
