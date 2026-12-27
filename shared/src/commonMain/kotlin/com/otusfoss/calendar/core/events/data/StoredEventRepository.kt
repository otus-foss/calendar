package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.OccurrenceOrder
import com.otusfoss.calendar.core.events.domain.ReminderTiming
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.domain.eventIdentity
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.core.sync.domain.ImpossibleChange
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateRange
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration

/**
 * The events of [devices]: its stored objects, with the waiting changes, expanded into occurrences.
 * Changes go through its queue, and [moves] keeps where they took an occurrence. Reading and writing
 * run in [work].
 */
class StoredEventRepository(
    private val devices: DeviceCalendars,
    private val clock: DeviceClock = DeviceClock(),
    private val work: CoroutineContext = Dispatchers.Default,
    private val moves: EventMoves = EventMoves(),
) : EventRepository {
    private val spans = PerEvent { it.span() }
    private val snapshots = devices.snapshots(clock.zones())

    override fun occurrences(days: LocalDateRange): Flow<List<Occurrence>> =
        snapshots
            .map { snapshot ->
                snapshot.shown(days).map { Listed(it.occurrence(), it.reminders(), it.reminderTiming()) }.inOrder()
            }.distinctUntilChanged()
            .map { listed -> listed.map { it.occurrence } }
            .flowOn(work)

    override fun event(key: OccurrenceKey): Flow<EventDetails?> =
        flow {
            val followed = FollowedOccurrence(key)
            // A move is recorded before the events show it but can arrive after them, so it is read here.
            // The status ends the wait for an account to be read, which need not change an event.
            val read =
                combine(snapshots, moves.all, devices.copy.status) { snapshot, _, _ ->
                    followed.read(snapshot, moves.all.value)
                }
            emitAll(read.filter { it != null || !devices.mayBeUnread(key.event.account) })
        }.distinctUntilChanged()
            .flowOn(work)

    override fun picked(key: OccurrenceKey) {
        // The reminder of a date that has moved since names nothing now, and still leads to it.
        if (current().details(key) != null) moves.forget(key)
    }

    override fun clashes(
        time: EventTime,
        except: EventKey?,
    ): Flow<List<Occurrence>> =
        snapshots
            .map { snapshot ->
                val left = except?.let { eventIdentity(snapshot.stored(it)?.uid, it) }
                snapshot
                    .shown(time.days)
                    .map { it.occurrence() }
                    .sortedWith(ListOrder)
                    .filter { it.counted && (it.busy || it.awaitsAnswer) }
                    .filter { it.time.clashesWith(time) && it.identity != left }
            }.distinctUntilChanged()
            .flowOn(work)

    override suspend fun save(
        draft: EventDraft,
        scope: SeriesScope,
    ): ChangeResult =
        withContext(work) {
            var accepted = true
            // The block runs while the queue is locked, so what it reads is what it changes.
            val result = devices.events.save(draft.form) { accepted = write(current(), draft, scope, moves) }
            if (accepted) return@withContext result
            devices.refusedForms.keep(draft.calendar.account.loginId, draft.form)
            ChangeResult.Refused
        }

    override suspend fun delete(
        key: OccurrenceKey,
        scope: SeriesScope,
    ): HeldChange =
        withContext(work) {
            var accepted = true
            val held = devices.events.hold { accepted = remove(current(), key, scope) }
            if (accepted) held else ImpossibleChange
        }

    private fun current() =
        EventSnapshot(
            devices.events.events.value
                .orEmpty(),
            devices.events.invitations.value,
            devices.copy.state.value
                .eventCalendars(),
            clock.zone(),
        )

    /** Every occurrence of [days] that a view shows. */
    private suspend fun EventSnapshot.shown(days: LocalDateRange): List<EventReading> =
        spans
            .of(events)
            .entries
            .filter { it.value.value?.canTouch(days) == true }
            .flatMap { (key, made) -> readings(key, made.event, days) }
            .filterNot { it.hidden }

    private fun EventSnapshot.readings(
        key: EventKey,
        stored: CalendarEvent,
        days: LocalDateRange,
    ): List<EventReading> {
        val calendar = calendars.of(key, stored)?.takeIf { it.shownAs.shown } ?: return emptyList()
        return stored
            .occurrences(days.start, days.endInclusive, zone)
            .mapNotNull { reading(key, stored, it, calendar) }
    }
}

/** An occurrence with its reminders, which it does not carry, so a change of them alone is told too. */
private data class Listed(
    val occurrence: Occurrence,
    val reminders: List<Duration>,
    val timing: ReminderTiming,
)

private fun List<Listed>.inOrder(): List<Listed> = sortedWith(compareBy(ListOrder) { it.occurrence })

// Display order, and then the keys, so equal events keep their places from one reading to the next.
internal val ListOrder: Comparator<Occurrence> =
    OccurrenceOrder
        .thenBy { it.key.event.account.loginId }
        .thenBy { it.key.event.account.accountId }
        .thenBy { it.key.event.id }
        .thenBy { it.key.recurrenceId }
