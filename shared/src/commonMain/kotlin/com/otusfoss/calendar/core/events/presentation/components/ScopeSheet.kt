package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.rows.components.RowGroup
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow

/**
 * Asks which occurrences of a series a change applies to, titled [title], such as "Save changes
 * to". A row closes the sheet and runs [onPick]. Without [onlyThis], as after the rule itself
 * changed, "Only this event" is left out, and without [following] "This and future events" is.
 */
@Composable
fun ScopeSheet(
    title: String,
    onPick: (SeriesScope) -> Unit,
    onDismiss: () -> Unit,
    onlyThis: Boolean = true,
    following: Boolean = true,
) {
    val pick = { scope: SeriesScope ->
        onDismiss()
        onPick(scope)
    }
    SheetFrame(title, onDismiss, done = null) {
        RowGroup(
            SeriesScope.entries
                .filter { onlyThis || it != SeriesScope.This }
                .filter { following || it != SeriesScope.Following }
                .map { scope -> { ScopeChoice(scope.label) { pick(scope) } } },
            Modifier.sheetBodyInset(),
        )
    }
}

@Composable
private fun ScopeChoice(
    label: String,
    onClick: () -> Unit,
) {
    // A box of its own makes the row the first in its parent, so only the card draws the lines.
    Box { SettingRow(label, onClick, Modifier.sheetRowInset()) }
}

private val SeriesScope.label: String
    get() =
        when (this) {
            SeriesScope.This -> "Only this event"
            SeriesScope.Following -> "This and future events"
            SeriesScope.All -> "All events"
        }
