package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.events.domain.EventSearch
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceOrder
import com.otusfoss.calendar.core.people.domain.Person
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Searches [events] by their title and place, and by the query's calendars and days. */
class FakeEventSearch(
    private val events: List<Occurrence> = SampleEvents.all,
    people: List<Person> = listOf(SamplePeople.nina, SamplePeople.eli, SamplePeople.ruby),
) : EventSearch {
    override val people = flowOf(people)

    override fun find(query: EventQuery): Flow<List<Occurrence>> =
        flowOf(if (query.blank) emptyList() else events.filter(query::matches).sortedWith(OccurrenceOrder))
}

private fun EventQuery.matches(event: Occurrence): Boolean =
    "${event.title} ${event.place.orEmpty()}".contains(text.trim(), ignoreCase = true) &&
        (calendars.isEmpty() || event.calendar in calendars) &&
        days?.let { event.time.start.date in it } != false
