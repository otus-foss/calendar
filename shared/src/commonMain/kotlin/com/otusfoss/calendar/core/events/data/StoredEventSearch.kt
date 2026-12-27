package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.events.domain.EventSearch
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.CoroutineContext

/**
 * Searches the events of [devices] in an index held in memory, which is made again only for the
 * events that changed. The work runs in [work].
 */
class StoredEventSearch(
    private val devices: DeviceCalendars,
    private val clock: DeviceClock = DeviceClock(),
    private val work: CoroutineContext = Dispatchers.Default,
) : EventSearch {
    private val index = PerEvent { it.searchEntry() }
    private val snapshots = devices.snapshots(clock.zones())

    override fun find(query: EventQuery): Flow<List<Occurrence>> {
        if (query.blank) return flowOf(emptyList())
        // Without days a series shows its next date, which passes while nothing of the events changes.
        val read = if (query.days != null) snapshots else snapshots.combine(everyMinute()) { snapshot, _ -> snapshot }
        return read.map { it.found(query) }.distinctUntilChanged().flowOn(work)
    }

    override val people: Flow<List<Person>> =
        snapshots.map { it.known() }.distinctUntilChanged().flowOn(work)

    private suspend fun EventSnapshot.found(query: EventQuery): List<Occurrence> {
        val terms = SearchTerms(query)
        val now = clock.clock.now().toLocalDateTime(zone)
        return index
            .of(events)
            .entries
            .filter {
                it.value.value.variants
                    .any(terms::matches)
            }.flatMap { (key, made) -> hits(Candidate(key, made.event, made.value), query, terms, now) }
            .sortedWith(ListOrder)
    }

    private fun EventSnapshot.hits(
        candidate: Candidate,
        query: EventQuery,
        terms: SearchTerms,
        now: LocalDateTime,
    ): List<Occurrence> {
        // A picked calendar is searched whether it is shown or not.
        val calendar =
            calendars.holding(candidate.key, candidate.event).firstOrNull {
                if (query.calendars.isEmpty()) it.shownAs.shown else it.shownAs.key in query.calendars
            }
        val span = candidate.entry.span
        if (calendar == null || span == null) return emptyList()
        val always = candidate.entry.variants.all(terms::matches)
        val read = { from: LocalDate, to: LocalDate ->
            candidate.event
                .occurrences(from, to, zone)
                .mapNotNull { reading(candidate.key, candidate.event, it, calendar) }
                .filter { !it.hidden && !it.declined && (always || terms.matches(it.occurrence.event.searchable())) }
                .map { it.occurrence() }
        }
        val days = query.days
        return when {
            days != null -> if (span.canTouch(days)) read(days.start, days.endInclusive) else emptyList()
            candidate.event.isRecurring -> listOfNotNull(nextOrLast(span, now, read))
            else -> read(span.first.plusDays(-ZONE_DAYS), span.first.plusDays(ZONE_DAYS))
        }
    }

    private suspend fun EventSnapshot.known(): List<Person> {
        val mine = calendars.ownAddresses()
        return index
            .of(events)
            .values
            // A copy of an event in another account is the same meeting.
            .distinctBy { it.event.uid ?: it }
            .filterNot { it.event.isCancelled || it.event.isDraft }
            .flatMap { made -> made.value.people.filterNot { it.email.lowercase() in mine } }
            .groupBy { it.email.lowercase() }
            .values
            .sortedWith(compareByDescending<List<Person>> { it.size }.thenBy { it.first().email.lowercase() })
            .map { seen -> seen.firstOrNull { !it.name.isNullOrBlank() } ?: seen.first() }
    }

    private class Candidate(
        val key: EventKey,
        val event: CalendarEvent,
        val entry: SearchEntry,
    )
}

/**
 * What a series counts with: its next occurrence, or else its last. It looks near today first, so a
 * series of many years is not expanded whole.
 */
private fun nextOrLast(
    span: EventSpan,
    now: LocalDateTime,
    read: (LocalDate, LocalDate) -> List<Occurrence>,
): Occurrence? {
    val today = now.date
    val from = today.plusDays(-ZONE_DAYS)
    // A series that starts later is looked for from its start, which a window from today may not reach.
    val ahead = maxOf(today, span.first)

    fun upcoming(days: Int) = read(from, ahead.plusDays(days)).find { it.time.end > now }
    val over = span.last?.let { it < from } == true
    val next = if (over) null else REACH.firstNotNullOfOrNull(::upcoming)
    return next
        ?: REACH.firstNotNullOfOrNull { read(today.plusDays(-it), today.plusDays(ZONE_DAYS)).lastOrNull() }
        ?: read(span.first.plusDays(-ZONE_DAYS), maxOf(today, span.first.plusDays(REACH.last()))).lastOrNull()
}

// How many days from today, or from a later start, an occurrence is looked for, a wider window each time none is found.
private val REACH = listOf(NEAR, A_YEAR, TEN_YEARS)

private const val NEAR = 40
private const val A_YEAR = 400
private const val TEN_YEARS = 4000
