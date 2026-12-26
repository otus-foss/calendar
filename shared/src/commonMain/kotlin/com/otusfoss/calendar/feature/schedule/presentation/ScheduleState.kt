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
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atTime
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
    /** The days read so far, which the app keeps while other pages are open. */
    private val window: ScheduleWindow = ScheduleWindow(sources.events, scope),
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

    private val today: LocalDate get() = now.date
    private val selected: LocalDate get() = selection.day ?: today
    private val month: YearMonth get() = selection.month ?: selected.yearMonth
    override val view: ScheduleView get() = settings.view

    init {
        scope.keep(window.reads) { tick() }
        change { this }
        scope.keep(sources.settings.settings) { settings = it }
        scope.keep(sources.calendars.accounts) { accounts = it }
        scope.keep(sources.sync.status) { status = it }
    }

    val ui: ScheduleUi
        get() {
            val days = ScheduleDays(window.loaded, account(), settings.showsDeclined)
            val listed = selection.listsDay || selected != today
            return ScheduleUi(
                view = view,
                today = today,
                time = now.time,
                selected = selected,
                month = month,
                weekStart = weekStart,
                load = loadOf(days, read = accounts != null && window.started, status),
                days = days,
                upcoming = if (listed) null else days.upcoming(now),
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
        // A day picked ahead follows the date once it is today, as today's selection always does.
        change { if (day == today) copy(day = null) else this }
    }

    private fun change(edit: ScheduleSelection.() -> ScheduleSelection) {
        selection = selection.edit()
        window.want(selected, month, weekStart)
    }
}

/** How far the events are: what the device has shows as soon as there is any, or the sync has run. */
private fun loadOf(
    days: ScheduleDays,
    /** Whether the accounts and some days have been read. A day that is not loaded yet shows empty. */
    read: Boolean,
    status: SyncStatus,
): ScheduleLoad =
    when {
        !read -> ScheduleLoad.Reading
        !status.connected -> ScheduleLoad.NoAccount
        status.loaded || !days.isEmpty -> ScheduleLoad.Ready
        status.problem != null -> ScheduleLoad.Failed
        else -> ScheduleLoad.Syncing
    }

/** Today's events that have not ended and tomorrow's, without the days that have none. */
private fun ScheduleDays.upcoming(now: LocalDateTime): List<Pair<LocalDate, List<Occurrence>>> =
    listOf(now.date, now.date.plus(1, DateTimeUnit.DAY))
        .map { day -> day to on(day).orEmpty().filter { it.time.end > now } }
        .filter { it.second.isNotEmpty() }

/** Keeps the latest of [flow], from its value now on. */
private fun <T> CoroutineScope.keep(
    flow: Flow<T>,
    keep: (T) -> Unit,
) {
    launch(start = CoroutineStart.UNDISPATCHED) { flow.collect { keep(it) } }
}

private const val MORNING_HOUR = 9
private const val LAST_HOUR = 23
private const val HALF_PAST = 30
private const val SECONDS_PER_MINUTE = 60
private val MORNING = LocalTime(MORNING_HOUR, minute = 0)

/** The start of an event made after the last full hour, which stays on its day. */
private val LAST_START = LocalTime(LAST_HOUR, minute = HALF_PAST)
