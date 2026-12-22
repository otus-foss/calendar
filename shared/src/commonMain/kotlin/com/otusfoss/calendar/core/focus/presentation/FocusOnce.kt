package com.otusfoss.calendar.core.focus.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester

/**
 * Puts the cursor in the field of [focus] once per visit of a page, not again after a rotation. A field
 * that can leave its page and come back needs [placed] kept outside it, or the cursor returns with it.
 */
@Composable
internal fun FocusOnce(
    focus: FocusRequester,
    placed: MutableState<Boolean> = rememberSaveable { mutableStateOf(false) },
) {
    LaunchedEffect(Unit) {
        if (placed.value) return@LaunchedEffect
        placed.value = true
        focus.requestFocus()
    }
}
