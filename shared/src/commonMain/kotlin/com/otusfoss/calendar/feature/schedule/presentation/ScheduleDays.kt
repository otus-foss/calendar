package com.otusfoss.calendar.feature.schedule.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** The events of one loaded range, by day. A day outside the range is not loaded, which is not the same as empty. */
internal class LoadedDays(
    val range: LocalDateRange,
    events: List<Occurrence>,
) {
    private val byDay: Map<LocalDate, List<Occurrence>> =
        events
            .flatMap { event -> event.daysIn(range).map { day -> day to event } }
            .groupBy({ it.first }, { it.second })

    val isEmpty: Boolean get() = byDay.isEmpty()

    /** The events that touch [day], in the repository's order; null when [day] is not loaded. */
    fun on(day: LocalDate): List<Occurrence>? = if (day in range) byDay[day].orEmpty() else null
}

/** The days the event touches that lie in [range]. */
private fun Occurrence.daysIn(range: LocalDateRange): LocalDateRange =
    maxOf(time.days.start, range.start)..minOf(time.days.endInclusive, range.endInclusive)

/**
 * The loaded events the Schedule's views read, of the account [scope] or of all. The ones the user
 * declined are among them only if [showsDeclined].
 */
@ConsistentCopyVisibility
data class ScheduleDays internal constructor(
    private val loaded: List<LoadedDays>,
    private val scope: AccountKey?,
    private val showsDeclined: Boolean,
) {
    /** The events that touch [day], whole days first; null until that day is loaded. */
    fun on(day: LocalDate): List<Occurrence>? =
        loaded
            .firstNotNullOfOrNull { it.on(day) }
            ?.filter { scope == null || it.calendar.account == scope }
            ?.filter { showsDeclined || !it.declined }

    /** Every event that touches a loaded day, in the order of a day. */
    val events: List<Occurrence>
        get() =
            loaded
                .flatMap { it.range }
                .distinct()
                .flatMap { on(it).orEmpty() }
                .distinctBy { it.calendar to it.key }
                .sortedWith(OccurrenceOrder)

    /** Whether no loaded day has an event, in any account. */
    val isEmpty: Boolean get() = loaded.all { it.isEmpty }
}

/**
 * The events of the weeks around the selected day and of the months around the shown one. Each range
 * is read on its own, and keeps its old events until the new ones are there. It lasts longer than the
 * page, so a page that comes back draws its days at once.
 */
class ScheduleWindow(
    private val events: EventRepository,
    scope: CoroutineScope,
) {
    private var near by mutableStateOf<LoadedDays?>(null)
    private var months by mutableStateOf<LoadedDays?>(null)
    private val wantedNear = MutableStateFlow<LocalDateRange?>(null)
    private val wantedMonths = MutableStateFlow<LocalDateRange?>(null)
    private val read = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    internal val loaded: List<LoadedDays> get() = listOfNotNull(near, months)

    /** Whether the days around the selected one have been read at least once. */
    internal val started: Boolean get() = near != null

    /** One item per read. The events also emit again when the device's zone changes, which can move the date. */
    internal val reads: Flow<Unit> get() = read

    init {
        scope.watch(wantedNear) { near = it }
        scope.watch(wantedMonths) { months = it }
    }

    internal fun want(
        selected: LocalDate,
        month: YearMonth,
        weekStart: DayOfWeek,
    ) {
        // Whole weeks, so paging day by day loads once a week: the strip's neighbors and the pager's.
        val sinceWeekStart = (selected.dayOfWeek.ordinal - weekStart.ordinal + DAYS_PER_WEEK) % DAYS_PER_WEEK
        val week = selected.minus(sinceWeekStart, DateTimeUnit.DAY)
        wantedNear.value = week.minus(DAYS_PER_WEEK, DateTimeUnit.DAY)..week.plus(NEAR_AFTER, DateTimeUnit.DAY)
        // Every day of the month grids before, at, and after the shown month.
        val first = month.minus(1, DateTimeUnit.MONTH).firstDay
        val last = month.plus(1, DateTimeUnit.MONTH).lastDay
        wantedMonths.value =
            first.minus(DAYS_PER_WEEK, DateTimeUnit.DAY)..last.plus(DAYS_PER_WEEK, DateTimeUnit.DAY)
    }

    private fun CoroutineScope.watch(
        wanted: MutableStateFlow<LocalDateRange?>,
        keep: (LoadedDays) -> Unit,
    ) {
        launch(start = CoroutineStart.UNDISPATCHED) {
            wanted.filterNotNull().collectLatest { range ->
                events.occurrences(range).collect {
                    read.tryEmit(Unit)
                    keep(LoadedDays(range, it))
                }
            }
        }
    }
}

private const val DAYS_PER_WEEK = 7

/** From the start of the selected week to the end of the next one but one, which a three day page can reach. */
private const val NEAR_AFTER = 20
