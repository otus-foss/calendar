package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.EventSearch
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDateRange

/** Stands where the repositories of events (package D1) go, so pages can connect to them. */
internal object NoEvents : EventRepository, EventSearch {
    override fun occurrences(days: LocalDateRange): Flow<List<Occurrence>> = flowOf(emptyList())

    override fun event(key: OccurrenceKey): Flow<EventDetails?> = flowOf(null)

    override fun clashes(
        time: EventTime,
        except: EventKey?,
    ): Flow<List<Occurrence>> = flowOf(emptyList())

    override suspend fun save(
        draft: EventDraft,
        scope: SeriesScope,
    ): ChangeResult = ChangeResult.Refused

    override suspend fun delete(
        key: OccurrenceKey,
        scope: SeriesScope,
    ): HeldChange = Nothing

    override fun find(query: EventQuery): Flow<List<Occurrence>> = flowOf(emptyList())

    override val people: Flow<List<Person>> = flowOf(emptyList())

    private object Nothing : HeldChange {
        override suspend fun undo() = Unit

        override suspend fun send() = ChangeResult.Refused
    }
}
