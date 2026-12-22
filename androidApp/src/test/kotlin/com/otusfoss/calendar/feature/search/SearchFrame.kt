package com.otusfoss.calendar.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.components.Header
import com.otusfoss.calendar.feature.search.presentation.components.Room
import com.otusfoss.calendar.feature.search.presentation.components.SearchEvents
import com.otusfoss.calendar.feature.search.presentation.components.rememberSearchPanel
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.designsystem.calendar.events.components.EventRow
import com.otusfoss.core.designsystem.calendar.month.components.MonthPill
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.components.PanelMotion
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.rows.components.entryNeighbors
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import kotlinx.datetime.Month
import kotlinx.datetime.YearMonth

/**
 * Stands in for the Schedule until it connects the search: it lends the search the places the
 * Schedule's contract names, with the chevron and back closing it.
 */
@Composable
internal fun SearchFrame(
    state: SearchState,
    events: SearchEvents,
) {
    val panel = rememberSearchPanel(state, events)
    BackHandler(state.open, state::close)
    val views = @Composable { ActionBar(BarAction(UiAction("New event", Res.drawable.symbol_add) {})) }
    ActionBarHost(
        if (state.open) panel.bar(views) else views,
        Modifier.fillMaxSize().background(OtusColors.bgRegular).belowControlPanel(),
    ) { padding ->
        Column(Modifier.fillMaxSize()) {
            val searching = state.open || panel.expansion.expanded
            ContextPanel(
                placement = if (panel.pills == null) ChipPlacement.None else ChipPlacement.Overlapping,
                navigation = { PanelNavigation("Back to schedule", state::close) },
                trailingAction = {},
                chips = panel.pills ?: {},
                motion =
                    if (searching) PanelMotion(expansion = panel.expansion) { panel.Room() } else PanelMotion(),
            ) {
                panel.Header(state::open) { MonthPill(YearMonth(2026, Month.OCTOBER), onPrevious = {}, onNext = {}) }
            }
            panel.results?.invoke(padding) ?: Day(padding)
        }
    }
}

/** The day under the panel, as the pictures show it behind a search that has nothing asked. */
@Composable
private fun Day(padding: PaddingValues) {
    val day = SampleEvents.all.filter { it.time.start.date == SampleEvents.day(14) && !it.time.allDay }
    Column(
        Modifier.padding(padding).padding(PageTokens.pageInset),
        verticalArrangement = Arrangement.spacedBy(EntryTokens.gap),
    ) {
        day.forEachIndexed { index, event ->
            EventRow(
                event.shownTitle,
                paddedClockTime(event.time.start.time),
                calendar = "",
                color = FolderColor.nearest(event.color),
                onClick = {},
                end = paddedClockTime(event.time.end.time),
                place = event.place,
                neighbors = entryNeighbors(index, day.size),
            )
        }
    }
}
