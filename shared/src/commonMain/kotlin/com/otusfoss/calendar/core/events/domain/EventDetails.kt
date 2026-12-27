package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.people.domain.Attendee
import kotlin.time.Duration
import kotlin.time.Instant

/** Everything the event page shows of one [occurrence]. */
data class EventDetails(
    val occurrence: Occurrence,
    val repeat: Repeat = Repeat.Never,
    /**
     * How long before the start the device reminds of it, soonest last; none for no reminder. A
     * reminder after the start, which another app can set, is left out.
     */
    val reminders: List<Duration> = emptyList(),
    val timing: ReminderTiming = ReminderTiming(),
    /** Everyone taking part, the organizer first; none for an event of the user alone. */
    val people: List<Attendee> = emptyList(),
    /** Whether anyone besides the organizer takes part, in it or in another date of its series. */
    val hasGuests: Boolean = people.any { !it.me && !it.organizer },
    /** Whether it is all that is left of a series that was ended, and not the date that was asked for. */
    val otherDate: Boolean = false,
    /** The rule of [Repeat.Custom] as it is written; null where it would not mean the same from this date. */
    val rule: String? = null,
)

/** What [EventDetails.reminders] alone do not say of when the device reminds. */
data class ReminderTiming(
    /** Those that count hours as they pass, as 24 hours before does, and not days on the calendar. */
    val inHours: Set<Duration> = emptySet(),
    /** Until when each was dismissed, on any device; one due by then stays quiet. */
    val dismissed: Map<Duration, Instant> = emptyMap(),
)
