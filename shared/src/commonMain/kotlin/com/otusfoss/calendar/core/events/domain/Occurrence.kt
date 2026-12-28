package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import kotlin.time.Duration

/**
 * An event as its account stores it: a single one, or a whole series. A key made on the device for
 * an event the server has not named yet stays valid after it has.
 */
data class EventKey(
    val account: AccountKey,
    val id: String,
) {
    /** Whether it is an invitation that is only in a mail, so no calendar holds the event yet. */
    val onlyInMail: Boolean get() = id.startsWith(IN_MAIL)

    companion object {
        // A JMAP id holds no colon, so none looks like it.
        private const val IN_MAIL = "invitation:"

        /** The key of the invitation to the event [uid] while only a mail has it. */
        fun ofInvitation(
            account: AccountKey,
            uid: String,
        ) = EventKey(account, IN_MAIL + uid)
    }
}

/**
 * One time an event takes place. [recurrenceId] names the occurrence of a series by its original
 * local start, such as `2026-10-14T09:30:00`; null for a single event.
 */
data class OccurrenceKey(
    val event: EventKey,
    val recurrenceId: String? = null,
)

/** One time an event takes place, with what lists and grids show of it. */
data class Occurrence(
    val key: OccurrenceKey,
    val calendar: CalendarKey,
    val title: String,
    val time: EventTime,
    val place: String? = null,
    /** The CSS color of its calendar; null when the calendar has none. */
    val color: String? = null,
    val repeats: Boolean = false,
    /** Whether it keeps the user busy. */
    val busy: Boolean = true,
    /** Whether its calendar counts it as the user's own time; one shared with them for viewing does not. */
    val counted: Boolean = true,
    /** Whether its organizer waits for the user's answer, so it is only proposed yet. */
    val awaitsAnswer: Boolean = false,
    /** Whether the user declined it. One declined with its whole series is not listed at all. */
    val declined: Boolean = false,
    val access: EventAccess = EventAccess(),
    /** The id every copy of its event shares, in whichever account it is; null where the server gives none. */
    val uid: String? = null,
) {
    /** The same for every copy of its event, so two accounts' copies are known as one. */
    val identity: Any get() = eventIdentity(uid, key.event)
}

/** An [occurrence] with how long before its start the device reminds of it, as in [EventDetails.reminders]. */
data class RemindedOccurrence(
    val occurrence: Occurrence,
    val reminders: List<Duration>,
    val timing: ReminderTiming = ReminderTiming(),
)

/** What tells one event from another: its [uid], or its [key] where a server gives none. */
fun eventIdentity(
    uid: String?,
    key: EventKey,
): Any = uid ?: key

/** What the user may do with an event. */
data class EventAccess(
    /** Change its title, time, place, and people, or delete it. An invitation belongs to its organizer. */
    val edit: Boolean = true,
    /** Say whether they come. */
    val answer: Boolean = false,
)

/** Display order: whole days first, then by start, then the longer one, then by title. */
val OccurrenceOrder: Comparator<Occurrence> =
    compareByDescending<Occurrence> { it.time.allDay }
        .thenBy { it.time.start }
        .thenByDescending { it.time.end }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
