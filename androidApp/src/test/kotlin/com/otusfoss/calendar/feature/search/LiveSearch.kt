package com.otusfoss.calendar.feature.search

import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.events.domain.EventSearch
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.OccurrenceOrder
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/**
 * A search over [events] that answers again when they change, knows who is [with] each, and notes each
 * query. It has not read [people] yet while they are null.
 */
class LiveSearch(
    events: List<Occurrence> = SampleEvents.all,
    private val with: Map<OccurrenceKey, Set<Person>> = emptyMap(),
    people: List<Person>? = listOf(SamplePeople.nina, SamplePeople.eli, SamplePeople.ruby),
) : EventSearch {
    val events = MutableStateFlow(events)
    val looked = mutableListOf<EventQuery>()

    val met = MutableStateFlow(people)

    override val people = met.filterNotNull()

    override fun find(query: EventQuery): Flow<List<Occurrence>> {
        looked += query
        return events.map { all -> all.filter { matches(query, it) }.sortedWith(OccurrenceOrder) }
    }

    private fun matches(
        query: EventQuery,
        event: Occurrence,
    ): Boolean =
        "${event.title} ${event.place.orEmpty()}".contains(query.text.trim(), ignoreCase = true) &&
            with[event.key].orEmpty().containsAll(query.people) &&
            (query.calendars.isEmpty() || event.calendar in query.calendars) &&
            query.days?.let { event.time.start.date <= it.endInclusive && event.time.lastDay >= it.start } != false
}
