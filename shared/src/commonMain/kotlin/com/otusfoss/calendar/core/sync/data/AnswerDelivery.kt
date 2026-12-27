package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.InvitationFile
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import kotlinx.serialization.json.JsonObject

/**
 * Puts [invitation], which is only in a mail so far, into [calendar] with the [answer] the user gives as
 * one of [identities], and has the server tell its organizer.
 */
internal fun EventChanges.answer(
    calendar: CalendarKey,
    invitation: CalendarEvent,
    identities: List<ParticipantIdentity>,
    answer: ParticipationStatus,
) {
    val event = InvitationFile(invitation, stored = null, identities).saving(calendar.id, answer)
    create(calendar, event, notify = true, split = null, answer)
}

/**
 * Gives the answer to an invitation that was only in a mail when the change was made, to the event the
 * server has for it by now, such as after an answer in Mail. Null when it has none, or when [change] is
 * no such answer.
 */
internal suspend fun CalendarAccountCalls.answerStored(
    change: WaitingChange,
    copy: DeviceCopy,
): Delivery? {
    val uid = change.uid()?.takeIf { change.answersMail }
    return uid?.let { eventsWithUid(it).firstOrNull() }?.let { stored ->
        val patch = copy.read().missingAnswer(change, stored)
        if (patch.isEmpty()) change.shows(stored) else answer(change, stored, patch, copy)
    }
}

private suspend fun CalendarAccountCalls.answer(
    change: WaitingChange,
    stored: CalendarEvent,
    patch: JsonObject,
    copy: DeviceCopy,
): Delivery {
    val serverId = stored.id ?: return Delivery.Unclear
    copy.update { it.markingSent(change.id) }
    val (set, read) = setEvents(update = mapOf(serverId to patch), notify = change.notify)
    val error = set.notUpdated[serverId]
    return if (error == null) {
        change.shows(readBack(read)?.firstOrNull() ?: CalendarEvent(stored.json.patched(patch)))
    } else {
        refused(error)
    }
}

/** Refuses [change], the answer to a mailed invitation, once its organizer called the meeting off. */
internal suspend fun calledOff(
    change: WaitingChange,
    copy: DeviceCopy,
): Delivery? {
    val answer = (change.action as ChangeAction.Create).takeIf { change.answersMail } ?: return null
    val off = copy.read().mail[change.account]?.calledOff(CalendarEvent(answer.properties)) == true
    return if (off) refused() else null
}

/** Whether [event] is what the server made of [create], so nothing is left to send. */
internal fun CopyState.isMadeBy(
    create: WaitingChange,
    event: CalendarEvent,
): Boolean =
    if (create.answersMail) {
        // Mail can have made it, with another answer.
        missingAnswer(create, event).isEmpty()
    } else {
        // What the account had before the create went out cannot be what it made.
        event.id !in (create.action as ChangeAction.Create).knownIds
    }

/** What the [stored] event lacks of [change], the answer to a mailed invitation; empty when it has it. */
private fun CopyState.missingAnswer(
    change: WaitingChange,
    stored: CalendarEvent,
): JsonObject {
    val action = change.action as ChangeAction.Create
    val answered = CalendarEvent(action.properties)
    val identities = accounts[change.account]?.addresses.orEmpty().map { identityOf(it) }
    val patch = InvitationFile(answered, stored, identities).saving(answered.calendarIds.first(), action.answer)
    return if (stored.json.holds(patch)) JsonObject(emptyMap()) else patch
}
