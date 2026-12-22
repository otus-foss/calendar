package com.otusfoss.calendar.app.pages

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.app.eventActions
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.schedule.presentation.components.ScheduleSearch
import com.otusfoss.calendar.feature.search.presentation.SearchSaved
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.components.Header
import com.otusfoss.calendar.feature.search.presentation.components.Room
import com.otusfoss.calendar.feature.search.presentation.components.SearchEvents
import com.otusfoss.calendar.feature.search.presentation.components.SearchPanel
import com.otusfoss.calendar.feature.search.presentation.components.rememberSearchPanel
import com.otusfoss.calendar.feature.search.presentation.searchSaver
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion

/**
 * The search over the Schedule. It searches the shown calendars of the chosen account, comes back as
 * it was after an opened event, and opens an invitation that still waits for an answer.
 */
@Composable
internal fun PageContext.rememberScheduleSearch(): ScheduleSearch {
    val scope = rememberCoroutineScope()
    val actions = eventActions(CalendarPage.Schedule)
    val events =
        remember(this, actions) {
            SearchEvents(
                open = { event -> navigation.go(event.foundPage()) },
                actions = actions::of,
            )
        }
    return rememberSearchOnSchedule(events) { saved ->
        SearchState(
            states.services.eventSearch,
            states.services.calendars.accounts,
            scope,
            DeviceClock(),
            { states.chosenAccount },
            saved,
        )
    }
}

/**
 * The search that [searching] makes, as the Schedule takes it, with [events] for what a result
 * does. It is saved with the page and made again from what was saved.
 */
@Composable
fun rememberSearchOnSchedule(
    events: SearchEvents,
    searching: (SearchSaved) -> SearchState,
): ScheduleSearch {
    val state = rememberSaveable(saver = searchSaver(searching)) { searching(SearchSaved()) }
    val panel = rememberSearchPanel(state, events)
    return remember(panel) { SearchOnSchedule(panel) }
}

private fun Occurrence.foundPage(): CalendarPage =
    if (awaitsAnswer) CalendarPage.Invitation(key.event, CalendarPage.Schedule) else CalendarPage.Event(key)

/** Puts the parts of [panel] in the places the Schedule lends its search. */
private class SearchOnSchedule(
    private val panel: SearchPanel,
) : ScheduleSearch {
    override val open: Boolean get() = panel.state.open
    override val expansion: PanelExpansion get() = panel.expansion
    override val pills: (@Composable ContextPanelScope.() -> Unit)? get() = panel.pills
    override val results: (@Composable (PaddingValues) -> Unit)? get() = panel.results

    override fun open() = panel.state.open()

    override fun close() = panel.state.close()

    @Composable
    override fun Header(
        pill: @Composable () -> Unit,
        onOpen: () -> Unit,
    ) = panel.Header(onOpen, pill)

    @Composable
    override fun Room() = panel.Room()

    override fun bar(schedule: @Composable () -> Unit): (@Composable () -> Unit)? = panel.bar(schedule)
}
