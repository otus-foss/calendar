package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.events.data.Participation
import com.otusfoss.calendar.core.events.data.occurrence
import com.otusfoss.calendar.core.events.data.recurrenceText
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.data.identityOf
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.core.jmap.calendars.edited
import com.otusfoss.core.jmap.calendars.eventPatch
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.patchedOccurrence
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject

/**
 * The patch that gives the answer [status] of the user, who takes part as one of [addresses]. It is
 * for the occurrence [recurrenceId] alone or for the whole series, as [scope] says, or without one as
 * [answersAlone] does. Null when the occurrence is gone, or when no [scope] was picked and it no longer
 * names the user: there is nothing left to tell what the answer is for.
 */
internal fun CalendarEvent.answered(
    recurrenceId: String?,
    scope: SeriesScope?,
    addresses: List<String>,
    status: ParticipationStatus,
    zone: TimeZone,
): JsonObject? {
    val asked =
        occurrence(recurrenceId, zone)
            ?.takeUnless { scope == null && Participation(it.event, addresses).mine == null }
            ?: return null
    val id = asked.recurrenceId
    val alone = id != null && scope?.equals(SeriesScope.This) ?: answersAlone(id, asked, addresses, zone)
    return if (alone) {
        patchedOccurrence(id, asked.event.answering(addresses, status))
    } else {
        answering(addresses, status)
    }
}

/**
 * Whether the user answers [date], the occurrence at [id], by itself: its answer is not the series', or
 * it has a time of its own. Once such a date is answered like its series, only its time still tells
 * that it was asked about alone. Until the series has an answer, every date asks for all of them.
 */
private fun CalendarEvent.answersAlone(
    id: LocalDateTime,
    date: EventOccurrence,
    addresses: List<String>,
    zone: TimeZone,
): Boolean {
    val answer = answerOf(addresses)
    val planned = CalendarEvent(JsonObject(json - "recurrenceOverrides")).occurrence(recurrenceText(id), zone)
    val ownTime = planned?.start != date.start || planned.end != date.end
    return date.event.answerOf(addresses) != answer || (ownTime && answer != ParticipationStatus.NeedsAction.value)
}

private fun CalendarEvent.answerOf(addresses: List<String>): String? =
    Participation(this, addresses).mine?.participationStatus

private fun CalendarEvent.answering(
    addresses: List<String>,
    status: ParticipationStatus,
): JsonObject = eventPatch(this, edited { answer(addresses.map { identityOf(it) }, status) })
