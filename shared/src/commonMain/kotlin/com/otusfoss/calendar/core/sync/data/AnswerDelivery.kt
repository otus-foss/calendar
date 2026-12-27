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
 * server has for it by now, such as after an answer in Mail. Null when it has none under that `uid`, or
 * when [change] is no such answer. Refused when what it has is not what was answered: another date or
 * organizer, an event the user was taken off, or one the organizer has moved since.
 */
internal suspend fun CalendarAccountCalls.answerStored(
    change: WaitingChange,
    copy: DeviceCopy,
): Delivery? {
    val uid = change.uid()?.takeIf { change.answersMail }
    val events = uid?.let { eventsWithUid(it) }.orEmpty()
    if (events.isEmpty()) return null
    val state = copy.read()
    val stored = events.firstOrNull { state.answers(change, it) }
    val patch = stored?.let { state.missingAnswer(change, it) }
    return when {
        stored == null || patch == null -> refused()
        patch.isEmpty() -> change.shows(stored)
        stored.movedSince(change.created()) -> refused()
        else -> answer(change, stored, patch, copy)
    }
}

private suspend fun CalendarAccountCalls.answer(
    change: WaitingChange,
    stored: CalendarEvent,
    patch: JsonObject,
    copy: DeviceCopy,
): Delivery {
    val serverId = stored.id ?: return Delivery.Unclear
    // It was there before this answer, so another answer on it is not a later one.
    copy.update { it.markingSent(change.id, setOf(serverId)) }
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
