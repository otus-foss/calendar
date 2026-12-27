package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.formatSpokenTimes
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleControls
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.calendar.feature.schedule.presentation.step
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.designsystem.calendar.grid.components.GridBlock
import com.otusfoss.core.designsystem.calendar.grid.components.TimeGrid
import com.otusfoss.core.designsystem.calendar.grid.components.rememberTimeGridScroll
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.pages.elements.PageHeading
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * One day, or three from the selected one, on the hours. A sideways swipe moves by that many, and
 * the pages share one scroll, so the hours stay where they are.
 */
@Composable
internal fun DayView(
    ui: ScheduleUi,
    /** The view this grid draws, which is not the chosen one while it fades out. */
    view: ScheduleView,
    controls: ScheduleControls,
    actions: ScheduleActions,
    padding: PaddingValues,
) {
    val scroll = rememberTimeGridScroll(opensAt(ui, view))
    DayPager(ui.selected, view.step, onTurn = controls::select) { first ->
        DayPage(ui.shownDays(first, view), ui, actions, scroll, padding)
    }
}

@Composable
private fun DayPage(
    days: List<LocalDate>,
    ui: ScheduleUi,
    actions: ScheduleActions,
    scroll: ScrollState,
    padding: PaddingValues,
) {
    val events = days.flatMap { ui.days.on(it).orEmpty() }.associateBy { it.blockId }
    val dates = LocalDateFormatter.current
    Column(Modifier.fillMaxSize()) {
        // Over several days each column has its own name.
        if (days.size == 1) {
            PageHeading(dates.formatLongDay(days.single()), Modifier.pageSideInset())
        }
        TimeGrid(
            days = days,
            blocks = events.map { (id, event) -> event.block(id, ui, dates) },
            today = ui.today,
            scroll = scroll,
            onBlock = { id -> events[id]?.let(actions.open) },
            onHold = actions.newEvent,
            modifier = Modifier.weight(1f),
            blockActions = { id -> events[id]?.let(actions.eventActions).orEmpty() },
            contentPadding = padding,
        )
    }
}

private fun Occurrence.block(
    id: String,
    ui: ScheduleUi,
    dates: DateFormatter,
): GridBlock {
    val shownPlace = place?.takeIf { it.isNotBlank() }
    val calendarName = "${ui.calendarNames[calendar].orEmpty()} calendar"
    // The grid's card adds "proposed" and "declined" itself.
    val spoken = listOfNotNull(shownTitle, dates.formatSpokenTimes(time), shownPlace, calendarName)
    return GridBlock(
        id = id,
        title = shownTitle,
        place = shownPlace,
        color = FolderColor.nearest(color),
        start = time.start,
        end = time.end,
        description = spoken.joinToString(),
        wholeDay = time.allDay,
        proposed = awaitsAnswer,
        declined = declined,
        busy = busy,
    )
}

/**
 * The full hour the grid opens on, so no line or title is cut at its top: the one before now when
 * today shows, else before the first event, else eight.
 */
private fun opensAt(
    ui: ScheduleUi,
    view: ScheduleView,
): LocalTime {
    val shown = ui.shownDays(view = view)
    val firstEvent = shown.flatMap { ui.startHours(it) }.minOrNull()
    val hour = if (ui.today in shown) ui.time.hour else firstEvent ?: MORNING
    return LocalTime((hour - 1).coerceAtLeast(0), minute = 0)
}

/** The hour the grid opens before when no day it shows has a timed event. */
private const val MORNING = 9

/** The hour each timed event of [day] starts in there: what began the day before stands from midnight. */
private fun ScheduleUi.startHours(day: LocalDate): List<Int> =
    days
        .on(day)
        .orEmpty()
        .map { it.time }
        .filterNot { it.allDay }
        .map { if (it.start.date < day) 0 else it.start.hour }
