package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleControls
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.calendar.feature.schedule.presentation.step
import com.otusfoss.core.designsystem.calendar.month.components.DateRoom
import com.otusfoss.core.designsystem.calendar.month.components.DateRoomState
import com.otusfoss.core.designsystem.calendar.month.components.DateStop
import com.otusfoss.core.designsystem.calendar.month.components.MonthPill
import com.otusfoss.core.designsystem.calendar.month.elements.CalendarDates
import com.otusfoss.core.designsystem.shared.pages.elements.isShortWindow
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.components.PanelMotion
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.theme.motion.motionTween
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the panel's room holds. */
private enum class PanelRoom { Dates, Search, None }

/**
 * The Schedule's panel: the chevron, the month's pill, and the week strip that opens into the month
 * and the year. In the Month view it rests on the month, or keeps only the header in a short window.
 * While search is open it takes the header and the room.
 */
@Composable
internal fun SchedulePanel(
    ui: ScheduleUi,
    controls: ScheduleControls,
    dates: CalendarDates,
    room: DateRoomState,
    search: ScheduleSearch?,
    resting: RestingRoom,
    onOpenNavigation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val month = ui.view == ScheduleView.Month
    LaunchedEffect(month) { if (month) room.show(DateStop.Week) }
    val pills = search?.pills

    ContextPanel(
        modifier,
        placement = if (pills != null) ChipPlacement.Overlapping else ChipPlacement.None,
        navigation = { Chevron(search, onOpenNavigation) },
        // An empty action gives the pill the same inset at the end as the chevron has at the start.
        trailingAction = if (search != null) ({}) else null,
        chips = pills ?: {},
        motion = panelMotion(ui, controls, dates, room, search, resting),
    ) {
        Header(ui, controls, room, search)
    }
}

/** The resting room under the header: its [height] now, and how much of it is [missing]. */
internal class RestingRoom(
    val height: Dp,
    val missing: Dp,
)

/** The week or the month, which search takes away while it is open, and a month on the page does. */
@Composable
internal fun restingRoom(
    ui: ScheduleUi,
    room: DateRoomState,
    search: ScheduleSearch?,
): RestingRoom {
    val onPage = ui.monthOnPage()
    val shown by animateFloatAsState(if (onPage || search?.open == true) 0f else 1f, motionTween())
    val full = room.motion {}.restingHeight
    val height = full * shown
    return RestingRoom(height, missing = if (onPage) 0.dp else full - height)
}

/** Whether the Month view's month is a card on the page rather than in the panel. */
@Composable
internal fun ScheduleUi.monthOnPage(): Boolean = view == ScheduleView.Month && isShortWindow()

/** The panel's room: the date room, search's, or none over a month on the page. */
@Composable
private fun panelMotion(
    ui: ScheduleUi,
    controls: ScheduleControls,
    dates: CalendarDates,
    room: DateRoomState,
    search: ScheduleSearch?,
    resting: RestingRoom,
): PanelMotion {
    val month = ui.view == ScheduleView.Month
    val onPage = ui.monthOnPage()
    val searching = search?.open == true
    // Search's room stays in use after it closes until it has shut, so the panel shrinks smoothly.
    val searchRoom = search != null && (search.expansion.expanded || (searching && !room.expansion.expanded))
    val shows =
        when {
            searchRoom -> PanelRoom.Search
            !onPage || room.expansion.expanded -> PanelRoom.Dates
            else -> PanelRoom.None
        }
    // Over shown results the panel does not drag open: the room would have no button to show them with.
    val drags =
        if (searchRoom) {
            search.expansion.takeIf { search.results == null || it.expanded }
        } else {
            room.expansion.takeIf { !month }
        }
    return PanelMotion(
        expansion = drags,
        expanded = {
            Crossfade(shows, Modifier.fillMaxSize(), animationSpec = motionTween()) { held ->
                when (held) {
                    PanelRoom.Dates -> Dates(ui, controls, dates, room)
                    PanelRoom.Search -> search?.Room()
                    PanelRoom.None -> Unit
                }
            }
        },
    ).resting(resting.height)
}

/** Opens the sidebar, or leaves search while it is open. */
@Composable
private fun Chevron(
    search: ScheduleSearch?,
    onOpenNavigation: () -> Unit,
) {
    if (search?.open == true) {
        PanelNavigation("Back to schedule", onClick = { search.close() })
    } else {
        PanelNavigation("Open navigation", onClick = onOpenNavigation)
    }
}

@Composable
private fun Dates(
    ui: ScheduleUi,
    controls: ScheduleControls,
    dates: CalendarDates,
    room: DateRoomState,
) {
    val onPage = ui.monthOnPage()
    DateRoom(
        room,
        ui.month,
        dates,
        onSelect = { picked ->
            if (ui.view == ScheduleView.Month) {
                controls.pickInMonth(picked.start)
            } else {
                controls.select(picked.start)
                room.show(DateStop.Week)
            }
        },
        // Fading out over a month on the page, its report of the day's month would undo a turn there.
        onShow = { if (!onPage) controls.show(it) },
    )
}

/** The pill, with search's button and field around it. */
@Composable
private fun Header(
    ui: ScheduleUi,
    controls: ScheduleControls,
    room: DateRoomState,
    search: ScheduleSearch?,
) {
    val scope = rememberCoroutineScope()
    val pill: @Composable () -> Unit = { SchedulePill(ui, controls, room) }
    if (search == null) {
        Box(Modifier.fillMaxWidth()) { pill() }
        return
    }
    search.Header(pill) {
        scope.launch {
            room.show(DateStop.Week)
            snapshotFlow { room.expansion.expanded }.first { !it }
            search.open()
        }
    }
}

/** The month's pill: it opens the date room, or turns the month in the Month view. */
@Composable
private fun SchedulePill(
    ui: ScheduleUi,
    controls: ScheduleControls,
    room: DateRoomState,
) {
    val today: (() -> Unit)? = if (ui.awayFromToday) controls::showToday else null
    Crossfade(ui.view == ScheduleView.Month, animationSpec = motionTween()) { month ->
        if (month) {
            MonthPill(ui.month, { controls.page(-1) }, { controls.page(1) }, Modifier.fillMaxWidth(), today)
        } else {
            MonthPill(ui.month, room, Modifier.fillMaxWidth(), today)
        }
    }
}
