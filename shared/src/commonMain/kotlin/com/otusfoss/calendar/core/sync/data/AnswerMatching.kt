package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.InvitationFile
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.core.jmap.calendars.participation
import kotlinx.serialization.json.JsonObject

/** Whether [event] is what the server made of [create], so nothing is left to send. */
internal fun CopyState.isMadeBy(
    create: WaitingChange,
    event: CalendarEvent,
): Boolean {
    // What the account had before the create went out cannot be what it made.
    val new = event.id !in (create.action as ChangeAction.Create).knownIds
    // Mail can have made the event of an answer, or answered it since.
    return if (create.answersMail) {
        answers(create, event) && (missingAnswer(create, event).isEmpty() || (new && answeredSince(create, event)))
    } else {
        new
    }
}

/**
 * Whether [stored] is the event [change] answers and still names the user. A series is not one of its
 * dates, and another organizer's event is not this one, though they share the `uid`.
 */
internal fun CopyState.answers(
    change: WaitingChange,
    stored: CalendarEvent,
): Boolean {
    val answered = change.created()
    val identities = identitiesOf(change.account)
    val same =
        stored.uid == answered.uid &&
            stored.recurrenceId == answered.recurrenceId &&
            stored.organizerAddress == answered.organizerAddress
    return same && InvitationFile(answered, stored, identities).current.participation(identities) != null
}

/** Whether the user gave the version of [stored] that [change] answers an answer of their own. */
private fun CopyState.answeredSince(
    change: WaitingChange,
    stored: CalendarEvent,
): Boolean {
    val mine = stored.participation(identitiesOf(change.account))?.value?.participationStatus
    return stored.sequence == change.created().sequence &&
        mine != null &&
        mine != ParticipationStatus.NeedsAction.value
}

/** What the [stored] event lacks of [change], the answer to a mailed invitation; empty when it has it. */
internal fun CopyState.missingAnswer(
    change: WaitingChange,
    stored: CalendarEvent,
): JsonObject {
    val answered = change.created()
    val patch =
        InvitationFile(answered, stored, identitiesOf(change.account))
            .saving(answered.calendarIds.first(), (change.action as ChangeAction.Create).answer)
    return if (stored.json.holds(patch)) JsonObject(emptyMap()) else patch
}

private fun CopyState.identitiesOf(account: AccountKey): List<ParticipantIdentity> =
    accounts[account]?.addresses.orEmpty().map { identityOf(it) }

internal fun WaitingChange.created(): CalendarEvent = CalendarEvent((action as ChangeAction.Create).properties)

/** Whether the organizer has given the event another time since the version [answered]. */
internal fun CalendarEvent.movedSince(answered: CalendarEvent): Boolean =
    sequence > answered.sequence && WHEN.any { json[it] != answered.json[it] }

private val WHEN = listOf("start", "duration", "timeZone", "showWithoutTime", "recurrenceRule")
