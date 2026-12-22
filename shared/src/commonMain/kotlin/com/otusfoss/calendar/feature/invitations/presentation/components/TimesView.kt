package com.otusfoss.calendar.feature.invitations.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.calendar.feature.invitations.presentation.DayOfPeople
import com.otusfoss.calendar.feature.invitations.presentation.StatusLine
import com.otusfoss.core.designsystem.calendar.grid.components.AvailabilityColumn
import com.otusfoss.core.designsystem.calendar.grid.components.AvailabilityGrid
import com.otusfoss.core.designsystem.calendar.grid.components.rememberTimeGridScroll
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens

/** The times of everyone on one day, under a header that says who is busy. It fills the page. */
@Composable
internal fun TimesView(
    status: StatusLine,
    shown: DayOfPeople,
    onNextFree: (() -> Unit)?,
    onBack: () -> Unit,
    bar: @Composable () -> Unit,
) {
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        onBackCompleted = onBack,
    )
    val scroll = rememberTimeGridScroll(shown.opensAt)
    ActionBarHost(bar, Modifier.fillMaxSize()) { padding ->
        Column(Modifier.fillMaxSize().belowControlPanel()) {
            ContextPanel(placement = ChipPlacement.None, navigation = { PanelNavigation("Back", onBack) }) {
                PanelTitle("Availability", Modifier.padding(start = PanelTokens.titleStart))
            }
            // A row that is first in its parent draws no line above it, which would double the header's edge.
            Box {
                SettingRow(
                    status.title,
                    onClick = null,
                    modifier = Modifier.saidAsItChanges(),
                    description = status.detail,
                    icon = Res.drawable.symbol_schedule,
                ) {
                    if (onNextFree != null) ValueButton("Next free time", "Next free time", onNextFree)
                }
            }
            AvailabilityGrid(
                day = shown.day,
                columns = shown.columns,
                scroll = scroll,
                modifier = Modifier.weight(1f),
                outline = shown.outline,
                contentPadding = padding,
            )
        }
    }
}

/** A status line that a screen reader reads again when what it says changes. */
internal fun Modifier.saidAsItChanges(): Modifier =
    semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
