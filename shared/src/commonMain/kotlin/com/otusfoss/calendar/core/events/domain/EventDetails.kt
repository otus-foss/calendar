package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.people.domain.Attendee
import kotlin.time.Duration

/** Everything the event page shows of one [occurrence]. */
data class EventDetails(
    val occurrence: Occurrence,
    val repeat: Repeat = Repeat.Never,
    /** How long before the start the device reminds of it, soonest last; none for no reminder. */
    val reminders: List<Duration> = emptyList(),
    /** Everyone taking part, the organizer first; none for an event of the user alone. */
    val people: List<Attendee> = emptyList(),
    val access: EventAccess = EventAccess(),
)

/** What the user may do with an event. */
data class EventAccess(
    /** Change its title, time, place, and people, or delete it. An invitation belongs to its organizer. */
    val edit: Boolean = true,
    /** Say whether they come. */
    val answer: Boolean = false,
)
