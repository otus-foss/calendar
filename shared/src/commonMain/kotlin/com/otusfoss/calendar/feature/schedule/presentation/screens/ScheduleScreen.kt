package com.otusfoss.calendar.feature.schedule.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import com.otusfoss.core.designsystem.calendar.grid.components.pinchSteps
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import kotlinx.datetime.LocalDateTime

/** The page the app opens on: the panel with its week strip, one of the four views, and the bar. */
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
    val room = rememberKeptDateRoom(ui.month, ui.weekStart)
    val dates = calendarDates(ui)
    val bar: @Composable () -> Unit = {
        ScheduleBar(ui.view, onView = controls::open, onNewEvent = { actions.newEvent(newEventStart()) })
    }

    ActionBarHost(
        bar = if (search?.open == true) search.bar(bar) else bar,
        modifier = modifier.fillMaxSize().belowControlPanel(),
    ) { padding ->
        Column {
            SchedulePanel(ui, controls, dates, room, search, actions.openNavigation)
            Box(Modifier.weight(1f).pinchSteps(onSpread = controls::spread, onPinch = controls::pinch)) {
                val results = search?.results
                if (results != null) results(padding) else ScheduleBody(ui, controls, actions, dates, padding)
            }
        }
    }
}
