package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.OccurrenceOrder
import com.otusfoss.calendar.core.events.domain.RemindedOccurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDateRange
import kotlin.time.Duration.Companion.minutes

/** Events in memory, which records what screens [saved] and [deleted]. */
class FakeEventRepository(
    events: List<Occurrence> = SampleEvents.all,
    /** Details that differ from the plain ones a listed event gets. */
    details: Map<OccurrenceKey, EventDetails> = emptyMap(),
    var result: ChangeResult = ChangeResult.Saved,
) : EventRepository {
    val events = MutableStateFlow(events)
    private val details = MutableStateFlow(details)
    val saved = mutableListOf<Pair<EventDraft, SeriesScope>>()
    val deleted = mutableListOf<Pair<OccurrenceKey, SeriesScope>>()

    override fun occurrences(days: LocalDateRange): Flow<List<Occurrence>> =
        events.map { all ->
            all
                .filter { it.time.days.start <= days.endInclusive && it.time.days.endInclusive >= days.start }
                .sortedWith(OccurrenceOrder)
        }

    override fun remindedOccurrences(days: LocalDateRange): Flow<List<RemindedOccurrence>> =
        combine(occurrences(days), details) { listed, own ->
            listed.map { own.of(it) }.map { RemindedOccurrence(it.occurrence, it.reminders, it.timing) }
        }

    /** A [key] without a date finds any date of its series, as the stored events do. */
    override fun event(key: OccurrenceKey): Flow<EventDetails?> =
        combine(events, details) { all, own ->
            val found =
                all.firstOrNull { it.key == key }
                    ?: all.firstOrNull { key.recurrenceId == null && it.key.event == key.event }
            found?.let { own[key] ?: own.of(it) }
        }

    private fun Map<OccurrenceKey, EventDetails>.of(occurrence: Occurrence): EventDetails =
        this[occurrence.key] ?: EventDetails(occurrence, reminders = listOf(15.minutes))

    override fun picked(key: OccurrenceKey) = Unit

    /** A change that arrives from elsewhere while a screen is open. */
    fun change(
        key: OccurrenceKey,
        to: EventDetails,
    ) = details.update { it + (key to to) }

    override fun clashes(
        time: EventTime,
        except: EventKey?,
    ): Flow<List<Occurrence>> =
        events.map { all ->
            val left = all.firstOrNull { it.key.event == except }?.identity
            all.filter { (it.busy || it.awaitsAnswer) && it.identity != left && it.time.clashesWith(time) }
        }

    override suspend fun save(
        draft: EventDraft,
        scope: SeriesScope,
    ): ChangeResult {
        saved += draft to scope
        return result
    }

    override suspend fun delete(
        key: OccurrenceKey,
        scope: SeriesScope,
    ): HeldChange {
        deleted += key to scope
        val before = events.value
        events.update { all -> all.filter { it.key != key } }
        return FakeHeldChange(result) { events.value = before }
    }
}

/** A change that remembers whether it was [sent] or [undone]. */
class FakeHeldChange(
    private val result: ChangeResult = ChangeResult.Saved,
    private val takeBack: () -> Unit = {},
) : HeldChange {
    var sent = false
        private set
    var undone = false
        private set

    override suspend fun undo() {
        undone = true
        takeBack()
    }

    override suspend fun send(): ChangeResult {
        sent = true
        return result
    }
}
