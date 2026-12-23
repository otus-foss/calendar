package com.otusfoss.calendar.feature.schedule.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.YearMonth
import kotlinx.datetime.plus
import kotlinx.datetime.yearMonth

/** What the Schedule shows at one moment. */
data class ScheduleUi(
    val view: ScheduleView,
    val today: LocalDate,
    /** The time of day on [today]. */
    val time: LocalTime,
    /** The one day every view is on. */
    val selected: LocalDate,
    /** The month the date room, the month card, and the pill show. */
    val month: YearMonth,
    val weekStart: DayOfWeek,
    val load: ScheduleLoad,
    val days: ScheduleDays,
    /** The coming events under the month, by day; null while the Month view lists the selected day. */
    val upcoming: List<Pair<LocalDate, List<Occurrence>>>?,
    val calendarNames: Map<CalendarKey, String>,
    /** Why the device's copy may be behind; null while it is not. */
    val problem: SyncProblem? = null,
    val syncing: Boolean = false,
) {
    /** The days that [view], Day or 3 days, shows from [first]. */
    fun shownDays(
        first: LocalDate = selected,
        view: ScheduleView = this.view,
    ): List<LocalDate> = List(view.step) { first.plus(it, DateTimeUnit.DAY) }

    /** Whether Today has somewhere to lead back from. */
    val awayFromToday: Boolean get() = selected != today || month != today.yearMonth
}

/** How many days one sideways swipe moves by, which is also how many the grid shows. Month turns by a month. */
val ScheduleView.step: Int get() = if (this == ScheduleView.ThreeDays) THREE_DAYS else 1

private const val THREE_DAYS = 3

/** How far the Schedule is in showing events. */
enum class ScheduleLoad {
    /** The device's copy is being read; nothing shows, so nothing flashes. */
    Reading,

    /** No account is connected, so nothing is on its way. */
    NoAccount,

    /** The first sync of an empty copy runs. */
    Syncing,

    /** The first sync of an empty copy failed. */
    Failed,

    /** What the device has shows. */
    Ready,
}

/** What the views ask of the Schedule's state. */
interface ScheduleControls {
    /** The view on screen, which the pinch steps from. */
    val view: ScheduleView

    fun select(day: LocalDate)

    /** Shows [month] without picking a day in it. */
    fun show(month: YearMonth)

    /** Moves by [steps] of the view: days, three days, or months. */
    fun page(steps: Int)

    /** A day tapped on the Month view's card, which lists it under the card. */
    fun pickInMonth(day: LocalDate)

    fun showToday()

    fun open(view: ScheduleView)

    /** Two fingers moved apart: Month, 3 days, Day. Agenda takes no part. */
    fun spread() {
        if (view in ZOOM) ZOOM.getOrNull(ZOOM.indexOf(view) + 1)?.let(::open)
    }

    /** Two fingers closed: Day, 3 days, Month. */
    fun pinch() {
        ZOOM.getOrNull(ZOOM.indexOf(view) - 1)?.let(::open)
    }
}

private val ZOOM = listOf(ScheduleView.Month, ScheduleView.ThreeDays, ScheduleView.Day)
