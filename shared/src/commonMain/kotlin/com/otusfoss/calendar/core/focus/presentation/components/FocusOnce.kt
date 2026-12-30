package com.otusfoss.calendar.core.focus.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester

/** Puts the cursor in the field of [focus] as it appears, and not again after a rotation. */
@Composable
internal fun FocusOnce(focus: FocusRequester) {
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (focused) return@LaunchedEffect
        focused = true
        focus.requestFocus()
    }
}
