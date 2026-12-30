package com.otusfoss.calendar.feature.schedule

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.app.pages.rememberSearchOnSchedule
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.presentation.EventActions
import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSelection
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSources
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleState
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleWindow
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleActions
import com.otusfoss.calendar.feature.schedule.presentation.screens.ScheduleScreen
import com.otusfoss.calendar.feature.search.LiveSearch
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.components.SearchEvents
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeCalendarSync
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakeSettingsRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek

/** A Schedule screen over the sample data, and what it asked of the app. */
internal class ScheduleScene(
    view: ScheduleView = ScheduleView.Agenda,
    val events: EventRepository = FakeEventRepository(),
    status: SyncStatus = SyncStatus(loaded = true),
    private val found: LiveSearch = LiveSearch(),
) {
    val settings = FakeSettingsRepository(CalendarSettings(view))
    val sync = FakeCalendarSync(status)
    val asked = mutableListOf<String>()
    val calendars = FakeCalendarRepository()
    val opened = mutableListOf<Occurrence>()
    private val clock = MovingClock()
    lateinit var state: ScheduleState
    lateinit var search: SearchState

    /** Whether another page is open, which takes the Schedule out of the composition as the app does. */
    var away by mutableStateOf(false)

    fun AndroidComposeTestRule<*, MainActivity>.show(
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        showInTheme(theme) {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                Content()
            }
        }
    }

    /** The page as `app` holds it: its events and what it saved outlast it while another page is open. */
    @Composable
    fun Content() {
        val pages = rememberSaveableStateHolder()
        val kept = rememberCoroutineScope()
        val days = remember { ScheduleWindow(events, kept) }
        if (!away) pages.SaveableStateProvider("schedule") { Page(days) }
    }

    @Composable
    private fun Page(days: ScheduleWindow) {
        val scope = rememberCoroutineScope()
        state = rememberState(days, scope)
        val held =
            EventActions(
                edit = { asked += "edit ${it.event.id}" },
                invite = { asked += "invite ${it.event.id}" },
                delete = { delete(scope, it) },
                answer = { event, answer -> asked += "$answer ${event.key.event.id}" },
            )
        val searchEvents = SearchEvents({ opened += it }, held::of)
        val searching =
            rememberSearchOnSchedule(searchEvents) { saved ->
                SearchState(found, calendars.accounts, scope, SampleCalendars.clock, saved = saved)
                    .also { search = it }
            }
        val actions =
            ScheduleActions(
                openNavigation = { asked += "navigation" },
                open = { asked += "open ${it.key.event.id}" },
                newEvent = { asked += "new $it" },
                refresh = { asked += "refresh" },
                eventActions = held::of,
            )
        ScheduleScreen(state.ui, state, actions, state::newEventStart, search = searching)
    }

    /** Saved as the app's page saves it. */
    @Composable
    private fun rememberState(
        days: ScheduleWindow,
        scope: CoroutineScope,
    ): ScheduleState {
        val stateOf = { selection: ScheduleSelection ->
            val sources = ScheduleSources(events, calendars, settings, sync)
            ScheduleState(sources, clock.device, scope, DayOfWeek.MONDAY, selection, days)
        }
        return rememberSaveable(
            saver =
                Saver<ScheduleState, Any>(
                    save = { with(ScheduleSelection.Saver) { save(it.selection) } },
                    restore = { saved -> ScheduleSelection.Saver.restore(saved)?.let(stateOf) },
                ),
        ) { stateOf(ScheduleSelection()) }
    }

    private fun delete(
        scope: CoroutineScope,
        event: Occurrence,
    ) {
        scope.launch { events.delete(event.key, SeriesScope.All) }
    }
}
