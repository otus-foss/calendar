package com.otusfoss.calendar.feature.schedule

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSelection
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSources
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleState
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleWindow
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleActions
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleSearch
import com.otusfoss.calendar.feature.schedule.presentation.screens.ScheduleScreen
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeCalendarSync
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakeSettingsRepository
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_search
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.shared.panels.components.rememberPanelExpansion
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek

/** A Schedule screen over the sample data, and what it asked of the app. */
internal class ScheduleScene(
    view: ScheduleView = ScheduleView.Agenda,
    val events: EventRepository = FakeEventRepository(),
    status: SyncStatus = SyncStatus(loaded = true),
) {
    val settings = FakeSettingsRepository(CalendarSettings(view))
    val sync = FakeCalendarSync(status)
    val asked = mutableListOf<String>()
    lateinit var state: ScheduleState
    val search = FakeScheduleSearch()

    /** Whether another page is open, which takes the Schedule out of the composition as the app does. */
    var away by mutableStateOf(false)

    fun AndroidComposeTestRule<*, MainActivity>.show(
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        val clock = MovingClock()
        showInTheme(theme) {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                // Both outlast the page, as they do in the app.
                val pages = rememberSaveableStateHolder()
                val kept = rememberCoroutineScope()
                val days = remember { ScheduleWindow(events, kept) }
                if (!away) pages.SaveableStateProvider("schedule") { Screen(clock, days) }
            }
        }
    }

    @Composable
    private fun Screen(
        clock: MovingClock,
        days: ScheduleWindow,
    ) {
        val scope = rememberCoroutineScope()
        val stateOf = { selection: ScheduleSelection ->
            val sources = ScheduleSources(events, FakeCalendarRepository(), settings, sync)
            ScheduleState(sources, clock.device, scope, DayOfWeek.MONDAY, selection, days)
        }
        // Saved as the app's page saves it.
        state =
            rememberSaveable(
                saver =
                    Saver<ScheduleState, Any>(
                        save = { with(ScheduleSelection.Saver) { save(it.selection) } },
                        restore = { saved -> ScheduleSelection.Saver.restore(saved)?.let(stateOf) },
                    ),
            ) { stateOf(ScheduleSelection()) }
        search.expansion = rememberPanelExpansion(listOf(300.dp), skips = false)
        val actions =
            ScheduleActions(
                openNavigation = { asked += "navigation" },
                openEvent = { asked += "event ${it.event.id}" },
                openInvitation = { asked += "invitation ${it.id}" },
                newEvent = { asked += "new $it" },
                refresh = { asked += "refresh" },
                eventActions = { event -> listOf(UiAction("Delete event") { delete(scope, event) }) },
            )
        ScheduleScreen(state.ui, state, actions, state::newEventStart, search = search)
    }

    private fun delete(
        scope: kotlinx.coroutines.CoroutineScope,
        event: Occurrence,
    ) {
        scope.launch { events.delete(event.key, SeriesScope.All) }
    }
}

/** Stands in for the search feature: the button at the pill's end, and a room with a name. */
internal class FakeScheduleSearch : ScheduleSearch {
    override var open by mutableStateOf(false)
        private set

    override lateinit var expansion: PanelExpansion

    override fun open() {
        open = true
        expansion.expandTo(1)
    }

    override fun close() {
        open = false
        expansion.collapse()
    }

    @Composable
    override fun Header(
        pill: @Composable () -> Unit,
        onOpen: () -> Unit,
    ) {
        if (open) {
            androidx.compose.material.Text("Search field")
        } else {
            Row {
                Box(Modifier.weight(1f)) { pill() }
                IconButton("Search", onOpen, look = IconButtonLook.Bare) { Symbol(Res.drawable.symbol_search) }
            }
        }
    }

    @Composable
    override fun Room() = androidx.compose.material.Text("Search room")

    override val pills: (@Composable ContextPanelScope.() -> Unit)? = null

    override fun bar(schedule: @Composable () -> Unit): (@Composable () -> Unit) = schedule

    override val results: (@Composable (PaddingValues) -> Unit)? = null
}
