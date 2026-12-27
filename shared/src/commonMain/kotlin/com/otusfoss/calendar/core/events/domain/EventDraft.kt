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
    /**
     * The event as it was when the draft was made of it: only what differs from that is a change. Null
     * compares with the event as it is when it is saved.
     */
    val before: EventDraft? = null,
    /** The rule of [Repeat.Custom] as it was written, for a deleted series that is made again. */
    val rule: String? = null,
)

/** The event as a draft that changes nothing yet, to copy a change over. */
fun EventDetails.toDraft(): EventDraft {
    val now =
        EventDraft(
            key = occurrence.key,
            calendar = occurrence.calendar,
            title = occurrence.title,
            time = occurrence.time,
            place = occurrence.place.orEmpty(),
            repeat = repeat,
            reminders = reminders,
            people = people.filterNot { it.me || it.organizer }.map { it.person },
        )
    return now.copy(before = now)
}
