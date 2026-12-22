package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_search
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction

/**
 * The bar under a search's room: Show and how many events match, which puts them on the page. It
 * comes once the room is open and still, and as soon as the keyboard starts to close.
 */
@Composable
internal fun SearchShowBar(panel: SearchPanel) {
    val keyboard = keyboardHolds()
    val count = panel.state.results?.size ?: return
    val expansion = panel.expansion
    if (keyboard || expansion.moving || expansion.position < 1f) return
    val label = if (count == 1) "Show 1 event" else "Show $count events"
    ActionBar(
        BarAction(
            UiAction(label, Res.drawable.symbol_search, enabled = count > 0, onClick = panel.state::showResults),
        ),
    )
}

/** Whether the keyboard is up or rising, rather than down or closing. */
@Composable
internal fun keyboardHolds(): Boolean {
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    val last = remember { IntArray(1) }
    val holds = keyboard > 0 && keyboard >= last[0]
    SideEffect { last[0] = keyboard }
    return holds
}
