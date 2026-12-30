package com.otusfoss.calendar.feature.invitations.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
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
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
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
            StatusRow(status, onNextFree)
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

/** The event's time and who is busy then, and a way to a better one while there is any. */
@Composable
private fun StatusRow(
    status: StatusLine,
    onNextFree: (() -> Unit)?,
) {
    SettingRow(
        status.title,
        onClick = null,
        modifier = Modifier.pageSideInset().padding(top = Spacing.l, bottom = Spacing.s).saidAsItChanges(),
        description = status.detail,
        icon = Res.drawable.symbol_schedule,
    ) {
        // As tall without the button, so the times below stay where they are when it goes.
        Box(Modifier.heightIn(min = Sizes.touchTarget)) {
            AnimatedVisibility(onNextFree != null, enter = fadeIn(motionTween()), exit = fadeOut(motionTween())) {
                ValueButton("Next free time", "Next free time", onClick = { onNextFree?.invoke() })
            }
        }
    }
}

/** A status line that a screen reader reads again when what it says changes. */
internal fun Modifier.saidAsItChanges(): Modifier =
    semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
