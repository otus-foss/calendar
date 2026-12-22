package com.otusfoss.calendar.feature.schedule.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.yearMonth
import kotlin.time.Duration.Companion.seconds

/** The repositories the Schedule reads. */
class ScheduleSources(
    val events: EventRepository,
    val calendars: CalendarRepository,
    val settings: SettingsRepository,
    val sync: CalendarSync,
)

/**
 * The Schedule's state: the view, the selected day, the month shown, and the events of the days
 * around them. A selection on today follows the date past midnight. Every collection starts at once,
 * so a page that comes back draws what the device has in its first frame.
 */
class ScheduleState(
    private val sources: ScheduleSources,
    private val clock: DeviceClock,
    private val scope: CoroutineScope,
    private val weekStart: DayOfWeek,
    start: ScheduleSelection = ScheduleSelection(),
    /** The account whose events show, or null for every account. */
    private val account: () -> AccountKey? = { null },
) : ScheduleControls {
    /** What the user picked, which the page saves. */
    var selection by mutableStateOf(start)
        private set

    private var now by mutableStateOf(clock.now())
    private var settings by mutableStateOf(sources.settings.settings.value)
    private var accounts by mutableStateOf(sources.calendars.accounts.value)
    private var status by mutableStateOf(sources.sync.status.value)
    private var near by mutableStateOf<LoadedDays?>(null)
    private var shownMonths by mutableStateOf<LoadedDays?>(null)
    private val wantedNear = MutableStateFlow<LocalDateRange?>(null)
    private val wantedMonths = MutableStateFlow<LocalDateRange?>(null)

    private val today: LocalDate get() = now.date
    private val selected: LocalDate get() = selection.day ?: today
    private val month: YearMonth get() = selection.month ?: selected.yearMonth
    private val view: ScheduleView get() = settings.view

    init {
        want()
        collect(sources.settings.settings) { settings = it }
        collect(sources.calendars.accounts) { accounts = it }
        collect(sources.sync.status) { status = it }
        watch(wantedNear) { near = it }
        watch(wantedMonths) { shownMonths = it }
    }

    val ui: ScheduleUi
        get() {
            val days = ScheduleDays(listOfNotNull(near, shownMonths), account())
            val listed = selection.listsDay || selected != today
            return ScheduleUi(
                view = view,
                today = today,
                time = now.time,
                selected = selected,
                month = month,
                weekStart = weekStart,
                load = load(days),
                days = days,
                upcoming = if (listed) null else upcoming(days),
                calendarNames = accounts.orEmpty().calendars.associate { it.key to it.name },
                problem = status.problem,
                syncing = status.running,
            )
        }

    override fun select(day: LocalDate) = change { copy(day = day.takeIf { it != today }, month = null) }

    override fun show(month: YearMonth) = change { copy(month = month.takeIf { it != selected.yearMonth }) }

    override fun page(steps: Int) {
        if (view == ScheduleView.Month) {
            show(month.plus(steps, DateTimeUnit.MONTH))
        } else {
            select(selected.plus(steps * view.step, DateTimeUnit.DAY))
        }
    }

    override fun pickInMonth(day: LocalDate) {
        select(day)
        change { copy(listsDay = true) }
    }

    override fun showToday() = change { ScheduleSelection() }

    override fun open(view: ScheduleView) {
        if (view == this.view) return
        sources.settings.change { it.copy(view = view) }
        settings = sources.settings.settings.value
        change { copy(month = null, listsDay = false) }
    }

    override fun spread() {
        ZOOM.getOrNull(ZOOM.indexOf(view) + 1)?.takeIf { view in ZOOM }?.let(::open)
    }

    override fun pinch() {
        ZOOM.getOrNull(ZOOM.indexOf(view) - 1)?.let(::open)
    }

    /**
     * Where a new event starts: on the selected day, at the next full hour today and at 09:00 on
     * another day. After 23:00 it takes the day's last half hour.
     */
    fun newEventStart(): LocalDateTime {
        tick()
        if (selected != today) return selected.atTime(MORNING)
        val next = now.hour + 1
        return today.atTime(if (next <= LAST_HOUR) LocalTime(next, 0) else LAST_START)
    }

    /**
     * Keeps [today] current while the app is on screen: at once when it comes back, and each
     * minute, which covers midnight and a changed clock or zone. Runs until cancelled.
     */
    suspend fun keepTime(shown: Flow<Boolean>) {
        shown.collectLatest { visible ->
            while (visible) {
                tick()
                delay((SECONDS_PER_MINUTE - clock.now().second).seconds)
            }
        }
    }

    private fun tick() {
        val time = clock.now()
        if (time == now) return
        now = time
        want()
    }

    private fun change(edit: ScheduleSelection.() -> ScheduleSelection) {
        selection = selection.edit()
        want()
    }

    /** Asks for the days around the selection and the months around the shown one. */
    private fun want() {
        // Whole weeks, so paging day by day loads once a week: the strip's neighbors and the pager's.
        val week = selected.minus(weekStart.daysUntilDay(selected.dayOfWeek), DateTimeUnit.DAY)
        wantedNear.value = week.minus(DAYS_PER_WEEK, DateTimeUnit.DAY)..week.plus(NEAR_AFTER, DateTimeUnit.DAY)
        // Every day of the month grids before, at, and after the shown month.
        val first = month.minus(1, DateTimeUnit.MONTH).firstDay
        val last = month.plus(1, DateTimeUnit.MONTH).lastDay
        wantedMonths.value =
            first.minus(DAYS_PER_WEEK, DateTimeUnit.DAY)..last.plus(DAYS_PER_WEEK, DateTimeUnit.DAY)
    }

    private fun load(days: ScheduleDays): ScheduleLoad =
        when {
            accounts == null || days.on(selected) == null -> ScheduleLoad.Reading
            status.loaded || !days.isEmpty -> ScheduleLoad.Ready
            status.problem != null -> ScheduleLoad.Failed
            else -> ScheduleLoad.Syncing
        }

    /** Today's events that have not ended and tomorrow's, without the days that have none. */
    private fun upcoming(days: ScheduleDays): List<Pair<LocalDate, List<Occurrence>>> =
        listOf(today, today.plus(1, DateTimeUnit.DAY))
            .map { day -> day to days.on(day).orEmpty().filter { it.time.end > now } }
            .filter { it.second.isNotEmpty() }

    private fun <T> collect(
        flow: Flow<T>,
        keep: (T) -> Unit,
    ) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { flow.collect { keep(it) } }
    }

    /** Keeps the events of the [wanted] days, the old ones until the new ones are read. */
    private fun watch(
        wanted: MutableStateFlow<LocalDateRange?>,
        keep: (LoadedDays) -> Unit,
    ) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            wanted.filterNotNull().collectLatest { range ->
                sources.events.occurrences(range).collect { events ->
                    // The events also emit again when the device's zone changes, which can move the date.
                    tick()
                    keep(LoadedDays(range, events))
                }
            }
        }
    }
}

/** How many days lie from this weekday on to [day]. */
private fun DayOfWeek.daysUntilDay(day: DayOfWeek): Int = (day.ordinal - ordinal + DAYS_PER_WEEK) % DAYS_PER_WEEK

private val ZOOM = listOf(ScheduleView.Month, ScheduleView.ThreeDays, ScheduleView.Day)
private val MORNING = LocalTime(9, 0)
private val LAST_START = LocalTime(23, 30)
private const val LAST_HOUR = 23
private const val DAYS_PER_WEEK = 7

/** From the start of the selected week to the end of the next one but one, which a three day page can reach. */
private const val NEAR_AFTER = 20
private const val SECONDS_PER_MINUTE = 60
