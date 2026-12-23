package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.components.OccurrenceRow
import com.otusfoss.calendar.feature.search.presentation.SearchDay
import com.otusfoss.calendar.feature.search.presentation.formatResultDay
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.elements.PageHeading
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import com.otusfoss.core.designsystem.shared.rows.components.LocalEntriesOnRaised
import com.otusfoss.core.designsystem.shared.rows.components.entryNeighbors
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate

/** What matches, in the panel's room, under small day captions. */
@Composable
internal fun SearchMatches(
    panel: SearchPanel,
    modifier: Modifier,
) {
    // On the raised panel the cards take the page's color, so they stand out.
    CompositionLocalProvider(LocalEntriesOnRaised provides true) {
        ResultList(panel, panel.lists.room, PaddingValues(), modifier.fillMaxWidth()) { text ->
            Caption(text, Modifier.padding(horizontal = PageTokens.textInset).padding(top = Spacing.gutter))
        }
    }
}

/** What matches, on the page, under day headings as the Schedule has them. */
@Composable
internal fun SearchPage(
    panel: SearchPanel,
    contentPadding: PaddingValues,
) {
    ResultList(panel, panel.lists.page, contentPadding, Modifier.fillMaxSize()) { PageHeading(it) }
}

@Composable
private fun ResultList(
    panel: SearchPanel,
    list: LazyListState,
    around: PaddingValues,
    modifier: Modifier,
    heading: @Composable (String) -> Unit,
) {
    // Nothing shows until the first answer, so the list never flashes "No matching events".
    val days = panel.state.days ?: return
    val direction = LocalLayoutDirection.current
    val padding =
        PaddingValues(
            start = around.calculateStartPadding(direction) + PageTokens.pageInset,
            end = around.calculateEndPadding(direction) + PageTokens.pageInset,
            top = around.calculateTopPadding(),
            bottom = around.calculateBottomPadding() + PageTokens.pageInset,
        )
    LazyColumn(modifier, list, padding, verticalArrangement = Arrangement.spacedBy(EntryTokens.gap)) {
        if (days.isEmpty()) {
            item(key = "none") { Box(Modifier.padding(top = Spacing.l)) { PageNote("No matching events") } }
        }
        days.forEach { day -> resultDay(panel, day, heading) }
    }
}

private fun LazyListScope.resultDay(
    panel: SearchPanel,
    day: SearchDay,
    heading: @Composable (String) -> Unit,
) {
    item(key = day.date.toString()) {
        heading(LocalDateFormatter.current.formatResultDay(day.date, panel.state.clock.today()))
    }
    itemsIndexed(day.events, key = { _, event -> event.key.toString() }) { index, event ->
        ResultRow(panel, event, day.date, entryNeighbors(index, day.events.size))
    }
}

@Composable
private fun ResultRow(
    panel: SearchPanel,
    event: Occurrence,
    day: LocalDate,
    neighbors: EntryNeighbors,
) {
    val focus = LocalFocusManager.current
    OccurrenceRow(
        event,
        day,
        calendar =
            panel.state.accounts
                .find(event.calendar)
                ?.name
                .orEmpty(),
        actions = panel.events.actions(event),
        onOpen = {
            // The event opens over the search, without the keyboard.
            focus.clearFocus()
            panel.events.open(event)
        },
        neighbors = neighbors,
    )
}
