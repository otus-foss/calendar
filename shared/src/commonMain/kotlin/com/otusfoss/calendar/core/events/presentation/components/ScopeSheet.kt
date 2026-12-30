package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.rows.components.SheetRow
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens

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
        Column(Modifier.padding(bottom = SheetTokens.inset)) {
            SeriesScope.entries
                .filter { onlyThis || it != SeriesScope.This }
                .filter { following || it != SeriesScope.Following }
                .forEach { scope -> SheetRow(icon = null, scope.label, { pick(scope) }) }
        }
    }
}

private val SeriesScope.label: String
    get() =
        when (this) {
            SeriesScope.This -> "Only this event"
            SeriesScope.Following -> "This and future events"
            SeriesScope.All -> "All events"
        }
