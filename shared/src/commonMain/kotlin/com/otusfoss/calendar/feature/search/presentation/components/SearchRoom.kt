package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.designsystem.shared.panels.components.GROWN_EXPANDED_STOP
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion
import com.otusfoss.core.designsystem.shared.panels.components.PillRow
import com.otusfoss.core.designsystem.shared.panels.components.grownPanelHeight
import com.otusfoss.core.designsystem.shared.panels.components.grownStopHeight
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.QuickViewTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.ActionBarTokens
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/** What the panel grows for a search: the pills, then, once something is asked, what matches. */
@Composable
fun SearchPanel.Room() {
    Column(Modifier.fillMaxSize()) {
        PillRow(Modifier.padding(top = QuickViewTokens.moduleGap)) {
            SearchFilter.entries.forEach { filter ->
                SearchPill(filter, state) { picking.value = filter }
            }
        }
        if (!state.query.blank) SearchMatches(this@Room, Modifier.weight(1f))
    }
}

/**
 * The room's height: the pills and the grab handle until something is [asked], then the window below
 * the header row and above the keyboard, or above the action bar's place while the keyboard is down.
 */
@Composable
internal fun searchRoomHeight(asked: Boolean): Dp {
    if (!asked) return grownStopHeight(QuickViewTokens.moduleGap + Sizes.touchTarget)
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding() + ActionBarTokens.barInset
    val bar =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
            ActionBarTokens.height +
            ActionBarTokens.barInset * 2
    return grownPanelHeight(above = top + PanelTokens.headerRowHeight, below = maxOf(keyboard, bar))
}

/** Grows [expansion] while the search has a room to show, and runs [onLeave] when it is pushed shut. */
@Composable
internal fun FollowSearch(
    expansion: PanelExpansion,
    roomOpen: Boolean,
    onLeave: () -> Unit,
) {
    val leave by rememberUpdatedState(onLeave)
    val inRoom by rememberUpdatedState(roomOpen)
    LaunchedEffect(expansion, roomOpen) {
        // A room that came back open stays still, so its bar is there at once.
        when {
            roomOpen && expansion.stop == GROWN_EXPANDED_STOP && expansion.expanded -> Unit
            roomOpen -> expansion.expandTo(GROWN_EXPANDED_STOP)
            expansion.expanded -> expansion.collapse()
        }
    }
    LaunchedEffect(expansion) {
        // Only a room that was open and shut leaves the search, not the first reading.
        snapshotFlow { expansion.expanded }.distinctUntilChanged().drop(1).collect { open ->
            if (!open && inRoom) leave()
        }
    }
}
