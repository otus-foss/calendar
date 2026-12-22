package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.EventFormTarget
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.app.eventActions
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSelection
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSources
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleState
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleActions
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleSearch
import com.otusfoss.calendar.feature.schedule.presentation.screens.ScheduleScreen
import com.otusfoss.core.dateformat.firstDayOfWeek
import kotlinx.coroutines.launch

/** The first page. [search] is what search adds to it; without one the page has no search button. */
@Composable
internal fun SchedulePage(
    context: PageContext,
    search: ScheduleSearch? = null,
) {
    val state = rememberScheduleState(context)
    LaunchedEffect(state) { state.keepTime(context.states.services.visibility.shown) }
    ScheduleScreen(
        ui = state.ui,
        controls = state,
        actions = scheduleActions(context),
        newEventStart = state::newEventStart,
        search = search,
    )
}

/** The page's state, which keeps the selected day and the shown month while another page is open. */
@Composable
private fun rememberScheduleState(context: PageContext): ScheduleState {
    val services = context.states.services
    val scope = rememberCoroutineScope()
    val weekStart = remember { firstDayOfWeek() }
    val stateOf = { selection: ScheduleSelection ->
        ScheduleState(
            ScheduleSources(services.events, services.calendars, services.settings, services.sync),
            DeviceClock(),
            scope,
            weekStart,
            selection,
        ) { context.states.chosenAccount }
    }
    val saver =
        Saver<ScheduleState, Any>(
            save = { state -> with(ScheduleSelection.Saver) { save(state.selection) } },
            restore = { saved -> ScheduleSelection.Saver.restore(saved)?.let(stateOf) },
        )
    return rememberSaveable(services, saver = saver) { stateOf(ScheduleSelection()) }
}

@Composable
private fun scheduleActions(context: PageContext): ScheduleActions {
    val held = context.eventActions(CalendarPage.Schedule)
    val services = context.states.services
    val go = context.navigation::go
    return ScheduleActions(
        openNavigation = context.navigation.openSidebar,
        openEvent = { go(CalendarPage.Event(it, parent = CalendarPage.Schedule)) },
        openInvitation = { go(CalendarPage.Invitation(it, parent = CalendarPage.Schedule)) },
        newEvent = { go(CalendarPage.EventForm(EventFormTarget.New(it), parent = CalendarPage.Schedule)) },
        refresh = { services.work.launch { services.sync.refresh() } },
        eventActions = { held.of(it) },
    )
}
