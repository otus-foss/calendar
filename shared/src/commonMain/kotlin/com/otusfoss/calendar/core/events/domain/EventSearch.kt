package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.people.domain.Person
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDateRange

/** What a search looks for. A part left empty does not narrow it. */
data class EventQuery(
    val text: String = "",
    /** Events that all of these people take part in. */
    val people: Set<Person> = emptySet(),
    val calendars: Set<CalendarKey> = emptySet(),
    val days: LocalDateRange? = null,
) {
    /** Whether it looks for nothing yet. */
    val blank: Boolean get() = text.isBlank() && people.isEmpty() && calendars.isEmpty() && days == null
}

/** Searches the device's copy of every event, so it answers offline. */
interface EventSearch {
    /**
     * The events that match [query], in [OccurrenceOrder]. Every word of its text starts a word of
     * the title, the place, the notes, or someone's name or address. A series counts once, with its
     * next occurrence or else its last, unless the query names days. A blank query finds nothing.
     */
    fun find(query: EventQuery): Flow<List<Occurrence>>

    /** Everyone the user has events with, those of most events first. */
    val people: Flow<List<Person>>
}
