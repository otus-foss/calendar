package com.otusfoss.calendar.feature.schedule.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleControls
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleActions
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleBar
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleBody
import com.otusfoss.calendar.feature.schedule.presentation.components.SchedulePanel
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleSearch
import com.otusfoss.calendar.feature.schedule.presentation.components.calendarDates
import com.otusfoss.calendar.feature.schedule.presentation.components.rememberKeptDateRoom
import com.otusfoss.calendar.feature.schedule.presentation.components.restingRoom
import com.otusfoss.core.designsystem.calendar.grid.components.pinchSteps
import com.otusfoss.core.designsystem.calendar.month.components.DateStop
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.barReach
import com.otusfoss.core.designsystem.shared.actionbar.elements.BarFade
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import kotlinx.datetime.LocalDateTime

/** The page the app opens on: the panel with its dates, one of the four views, and the bar. */
@Composable
fun ScheduleScreen(
    ui: ScheduleUi,
    controls: ScheduleControls,
    actions: ScheduleActions,
    newEventStart: () -> LocalDateTime,
    modifier: Modifier = Modifier,
    search: ScheduleSearch? = null,
) {
    // Composed before search's parts, so a step back inside search wins over closing it.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = search?.open == true,
        onBackCompleted = { search?.close() },
    )
    val room = rememberKeptDateRoom(ui)
    val dates = calendarDates(ui)
    val bar: @Composable () -> Unit = {
        ScheduleBar(ui.view, onView = controls::open, onNewEvent = { actions.newEvent(newEventStart()) })
    }

    ActionBarHost(
        bar = if (search?.open == true) search.bar(bar) else bar,
        modifier = modifier.fillMaxSize().belowControlPanel(),
        fades = false,
    ) { padding ->
        val resting = restingRoom(ui, room, search)
        Column {
            SchedulePanel(ui, controls, dates, room, search, resting, actions.openNavigation)
            ViewOrResults(search?.results, padding, Modifier.weight(1f).fillMaxWidth()) {
                val pinching = Modifier.pinchSteps(onSpread = controls::spread, onPinch = controls::pinch)
                val barRoom = padding.barReach()
                Box(Modifier.restingHeight(resting.missing, barRoom, room.expansion::yearShown).then(pinching)) {
                    ScheduleBody(ui, controls, actions, dates, padding)
                }
            }
        }
    }
}

/**
 * The [view], or search's [results] in its place. What the view saved, such as the grid's hour and a
 * list's place, waits while the results cover it, so closing search shows the view as it was.
 */
@Composable
private fun ViewOrResults(
    results: (@Composable (PaddingValues) -> Unit)?,
    padding: PaddingValues,
    modifier: Modifier,
    view: @Composable () -> Unit,
) {
    val kept = rememberSaveableStateHolder()
    Box(modifier) {
        if (results != null) results(padding) else kept.SaveableStateProvider("view") { view() }
        BarFade(padding.calculateBottomPadding())
    }
}

/**
 * Keeps the view at its resting height while the panel's dates are away, [missing] that much, so its
 * scroll is never cut short. The view fades out with the [year], which stands alone, and as search's
 * room closes in on the [bar], or slivers of it would stay beside the bar.
 */
private fun Modifier.restingHeight(
    missing: Dp,
    bar: Dp,
    year: () -> Float,
) = layout { measurable, constraints ->
    val view = measurable.measure(constraints.offset(vertical = -missing.roundToPx()))
    val aboveBar = view.height - bar.toPx()
    layout(view.width, constraints.maxHeight) {
        val shown = minOf(aboveBar / Sizes.edgeFade.toPx(), 1f - year())
        // Not placed once gone, so nothing under the year takes a tap.
        if (shown > 0f) view.placeWithLayer(0, 0) { alpha = shown }
    }
}

/** How much of the way from the month to the year a panel with a date room is, from 0 to 1. */
private fun PanelExpansion.yearShown(): Float = (position - DateStop.Month.ordinal).coerceIn(0f, 1f)
