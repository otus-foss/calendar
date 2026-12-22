package com.otusfoss.calendar.app.pages

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.app.eventActions
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.search.presentation.SearchSaved
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.components.SearchEvents
import com.otusfoss.calendar.feature.search.presentation.components.SearchPanel
import com.otusfoss.calendar.feature.search.presentation.components.rememberSearchPanel
import com.otusfoss.calendar.feature.search.presentation.searchSaver
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.panels.components.PageSearch

/**
 * What search adds to the Schedule: the field in its header, the pills under it, and the results
 * over its content. The Schedule passes each part to the matching slot of its screen.
 */
internal class SearchSlots(
    val field: PageSearch,
    val pills: @Composable ContextPanelScope.() -> Unit,
    val results: @Composable ColumnScope.() -> Unit,
)

/**
 * Hands [page] the parts of search, or null while there is no search, and the page shows no search
 * button then. Package F3 builds search.
 */
@Composable
internal fun PageContext.WithSearch(page: @Composable (SearchSlots?) -> Unit) {
    page(null)
}

/**
 * The search over the Schedule's panel. It searches the shown calendars of the chosen account, comes
 * back as it was after an opened event, and opens an invitation that still waits for an answer.
 */
@Composable
internal fun PageContext.rememberScheduleSearchPanel(): SearchPanel {
    val scope = rememberCoroutineScope()

    fun searching(saved: SearchSaved) =
        SearchState(
            states.services.eventSearch,
            states.services.calendars.accounts,
            scope,
            DeviceClock(),
            { states.chosenAccount },
            saved,
        )
    val state = rememberSaveable(saver = searchSaver(::searching)) { searching(SearchSaved()) }
    val actions = eventActions(CalendarPage.Schedule)
    val events =
        remember(this, actions) {
            SearchEvents(
                open = { event -> navigation.go(event.foundPage()) },
                actions = actions::of,
            )
        }
    return rememberSearchPanel(state, events)
}

private fun Occurrence.foundPage(): CalendarPage =
    if (awaitsAnswer) CalendarPage.Invitation(key.event, CalendarPage.Schedule) else CalendarPage.Event(key)
