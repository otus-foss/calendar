package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_close
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.panels.components.ExpandingSearchField
import com.otusfoss.core.designsystem.shared.panels.components.PillSearch

/**
 * The panel's header row after the chevron: [resting], such as the month's pill, with the search
 * button at its end, which runs [onOpen] and grows into the search field. It also holds what the
 * search needs while the page shows: the room's motion, the keyboard, and the sheets of the pills.
 */
@Composable
fun SearchPanel.Header(
    onOpen: () -> Unit,
    resting: @Composable () -> Unit,
) {
    val focus = LocalFocusManager.current
    FollowSearch(expansion, state.roomOpen, state::leave)
    // Results on the page take the cursor, so a tap on the field is a fresh focus again; a closed
    // search gives the keyboard up.
    LaunchedEffect(state.showingResults, state.open) {
        if (state.showingResults || !state.open) focus.clearFocus()
    }
    ExpandingSearchField(
        PillSearch(
            state.query.text,
            state::type,
            onSubmit = {
                focus.clearFocus()
                state.showResults()
            },
            fieldModifier = searchFieldModifier(this),
        ),
        placeholder = "Search events",
        open = state.open,
        onOpen = onOpen,
        clear = clearAction(this),
        resting = resting,
    )
    picking.value?.let { SearchSheet(it, state) { picking.value = null } }
}

private fun clearAction(panel: SearchPanel): UiAction? {
    val state = panel.state
    val label = if (state.query.text.isEmpty()) "Clear filters" else "Clear search"
    return UiAction(label, Res.drawable.symbol_close, onClick = state::clear).takeIf { state.clearable }
}

/** Gives the field the keyboard as the search opens; focusing or tapping it brings the room back. */
@Composable
private fun searchFieldModifier(panel: SearchPanel): Modifier {
    val state = panel.state
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val currentKeyboard by rememberUpdatedState(keyboard)
    LaunchedEffect(state.wantsKeyboard) {
        if (!state.wantsKeyboard) return@LaunchedEffect
        // The field joins the layout on the next frame.
        withFrameNanos {}
        requester.requestFocus()
        keyboard?.show()
        state.keyboardShown()
    }
    return Modifier
        .focusRequester(requester)
        .onFocusChanged { if (it.isFocused) state.edit() }
        // Any tap brings the keyboard, also on a field that kept its focus while the keyboard went.
        .pointerInput(state) {
            awaitEachGesture {
                awaitFirstDown(pass = PointerEventPass.Initial)
                if (waitForUpOrCancellation(PointerEventPass.Initial) != null) {
                    currentKeyboard?.show()
                    state.edit()
                }
            }
        }
}
