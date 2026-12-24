package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.people.domain.Person
import kotlin.time.Duration

/**
 * An event as the form has it. Only what differs from the stored event is changed, so a rule, a
 * time zone, or a property the app does not know stays as it was.
 */
data class EventDraft(
    /** The occurrence it changes; null for a new event. */
    val key: OccurrenceKey? = null,
    val calendar: CalendarKey,
    val title: String = "",
    val time: EventTime,
    val place: String = "",
    val repeat: Repeat = Repeat.Never,
    val reminders: List<Duration> = emptyList(),
    /** The people invited, without the user. */
    val people: List<Person> = emptyList(),
    /** The form it was typed in, as text to offer again if the event cannot be saved; empty without one. */
    val form: List<String> = emptyList(),
)
