package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.rowsBefore
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.panels.components.GROWN_EXPANDED_STOP
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.shared.panels.components.rememberPanelExpansion
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.withIndex

/** What tapping a found event does, and what holding it offers. */
class SearchEvents(
    val open: (Occurrence) -> Unit,
    val actions: (Occurrence) -> List<UiAction>,
)

/**
 * The parts of the search that a page with a control panel puts in place: [Header] in the panel's
 * header row, [Room] in the room the panel grows by [expansion], [pills] across its edge, [results]
 * in place of the page, and [bar] at the bottom. The page closes the search from the panel's chevron
 * and from system back, and shuts its own rooms before it opens it. Make one with
 * [rememberSearchPanel].
 */
@Stable
class SearchPanel internal constructor(
    val state: SearchState,
    /** The room the panel grows for the search. It stays in use until it has closed. */
    val expansion: PanelExpansion,
    internal val lists: SearchLists,
    internal val picking: MutableState<SearchFilter?>,
) {
    internal var events by mutableStateOf(SearchEvents({}, { emptyList() }))

    private val chips: @Composable ContextPanelScope.() -> Unit = {
        SearchFilter.entries.forEach { filter ->
            // Over the results a pill goes back to the room, as in Mail's inbox.
            item(filter) { SearchPill(filter, state, state::edit) }
        }
    }

    private val page: @Composable (PaddingValues) -> Unit = { SearchPage(this, it) }

    /**
     * The pills across the panel's edge while the results are on the page, else null. They wait until
     * the room has closed, so they never show in both places.
     */
    val pills: (@Composable ContextPanelScope.() -> Unit)?
        get() = chips.takeIf { state.showingResults && !expansion.expanded }

    /** The results in place of the page, or null to leave the page. */
    val results: (@Composable (PaddingValues) -> Unit)?
        get() = page.takeIf { state.showingResults }

    /**
     * The bottom bar while the search is open: [schedule] while nothing is asked and the keyboard is
     * down, the bar that shows the results once something is, and none under results on the page.
     */
    fun bar(schedule: @Composable () -> Unit): (@Composable () -> Unit)? =
        when {
            state.showingResults -> null
            state.query.blank -> ({ if (!keyboardHolds()) schedule() })
            else -> ({ SearchShowBar(this) })
        }
}

/** The scroll positions of the results, in the room and on the page. */
internal class SearchLists(
    val room: LazyListState,
    val page: LazyListState,
)

@Composable
fun rememberSearchPanel(
    state: SearchState,
    events: SearchEvents,
): SearchPanel {
    val asking = !state.query.blank
    // A search that comes back, such as from an opened event, stands open from the first frame.
    val startsAt = remember(state) { if (state.roomOpen) GROWN_EXPANDED_STOP else 0 }
    val expansion = rememberPanelExpansion(listOf(searchRoomHeight(asking)), content = asking, startsAt = startsAt)
    val room = rememberLazyListState()
    val page = rememberLazyListState()
    val picking = rememberSaveable { mutableStateOf<SearchFilter?>(null) }
    val panel = remember(state, expansion) { SearchPanel(state, expansion, SearchLists(room, page), picking) }
    panel.events = events
    StartForNewResults(state, panel.lists)
    return panel
}

/**
 * Takes both lists to what is coming when they answer something else, with what is over above it. A
 * search that comes back, such as from an opened event, keeps the place it was left at.
 */
@Composable
private fun StartForNewResults(
    state: SearchState,
    lists: SearchLists,
) {
    LaunchedEffect(state, lists) {
        val cameBack = state.query
        snapshotFlow { state.answered }
            .filterNotNull()
            .withIndex()
            .filterNot { (index, answered) -> index == 0 && answered == cameBack }
            .collect {
                val start = state.days.orEmpty().rowsBefore(state.clock.today())
                lists.room.requestScrollToItem(start)
                lists.page.requestScrollToItem(start)
            }
    }
}
