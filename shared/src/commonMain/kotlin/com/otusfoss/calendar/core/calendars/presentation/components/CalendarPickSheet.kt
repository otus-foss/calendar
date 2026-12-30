package com.otusfoss.calendar.core.calendars.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/**
 * Picks a calendar that takes events, each behind a dot of its color. Pass one of the [accounts]
 * alone to move an event within it. Done runs [onPick] when another calendar than [selected] was
 * chosen.
 */
@Composable
fun CalendarPickSheet(
    title: String,
    accounts: List<CalendarAccount>,
    selected: CalendarKey?,
    onPick: (CalendarKey) -> Unit,
    onDismiss: () -> Unit,
) {
    val writable = accounts.calendars.filter { it.access.editEvents }
    ChoiceSheet(
        title,
        ChoiceOptions(writable.map { it.key }, selected),
        row = { key ->
            val calendar = writable.first { it.key == key }
            ChoiceRow(calendar.name, swatch = FolderColor.nearest(calendar.color))
        },
        onSelect = { picked -> if (picked != null && picked != selected) onPick(picked) },
        onDismiss = onDismiss,
        saveOnDone = SaveOnDone(),
    )
}
