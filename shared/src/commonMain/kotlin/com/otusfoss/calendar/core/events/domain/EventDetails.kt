package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.people.domain.Attendee
import kotlin.time.Duration

/** Everything the event page shows of one [occurrence]. */
data class EventDetails(
    val occurrence: Occurrence,
    val repeat: Repeat = Repeat.Never,
    /**
     * How long before the start the device reminds of it, soonest last; none for no reminder. A
     * reminder after the start, which another app can set, is left out.
     */
    val reminders: List<Duration> = emptyList(),
    /** Everyone taking part, the organizer first; none for an event of the user alone. */
    val people: List<Attendee> = emptyList(),
)

/** Whether anyone besides the user and the organizer takes part. */
val EventDetails.hasGuests: Boolean get() = people.any { !it.me && !it.organizer }
