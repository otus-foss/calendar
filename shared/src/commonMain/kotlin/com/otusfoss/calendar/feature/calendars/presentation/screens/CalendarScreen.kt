package com.otusfoss.calendar.feature.calendars.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.calendars.domain.follow
import com.otusfoss.calendar.feature.calendars.presentation.CalendarActions
import com.otusfoss.core.designsystem.shared.overlays.components.InputSheet
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import com.otusfoss.core.designsystem.shared.settings.components.DependentSettings
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/**
 * One calendar's name, color, and visibility. A calendar the server doesn't let the user change can
 * only be shown or hidden; one it has yet to make can be changed. The page follows that one to the
 * key the server gives it. Once [accounts] are known and none holds it any more, the page closes.
 */
@Composable
fun CalendarScreen(
    accounts: List<CalendarAccount>?,
    key: CalendarKey,
    actions: CalendarActions,
) {
    val calendar = accounts?.follow(key)
    val removed = accounts != null && calendar == null
    LaunchedEffect(removed) { if (removed) actions.onBack() }
    Subpage(calendar?.name ?: "Calendar", actions.onBack) {
        if (calendar != null) CalendarRows(calendar, actions)
    }
}

@Composable
private fun CalendarRows(
    calendar: UserCalendar,
    actions: CalendarActions,
) {
    val color = FolderColor.nearest(calendar.color)
    var renaming by rememberSaveable { mutableStateOf(false) }
    var coloring by rememberSaveable { mutableStateOf(false) }
    Column {
        DependentSettings(enabled = calendar.access.editEvents || calendar.pending) {
            SettingRow("Name", { renaming = true }) { ValueButton(calendar.name) }
            SettingRow("Color", { coloring = true }) { ValueButton(color.label) }
        }
        SettingToggleRow("Show events", calendar.shown, { actions.onShownChange(calendar.key, it) })
    }
    if (renaming) RenameSheet(calendar.name, { actions.onRename(calendar.key, it) }) { renaming = false }
    if (coloring) ColorSheet(color, { actions.onRecolor(calendar.key, it) }) { coloring = false }
}

@Composable
private fun RenameSheet(
    name: String,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) = InputSheet(
    "Rename calendar",
    label = "Name",
    confirmLabel = "Rename",
    onConfirm = onRename,
    onDismiss = onDismiss,
    initial = name,
    problem = { typed -> "Enter a name".takeIf { typed.isBlank() } },
)

/** The eight colors. A server's other color is checked as the nearest of them and kept until another is picked. */
@Composable
private fun ColorSheet(
    color: FolderColor,
    onPick: (FolderColor) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceSheet(
    "Color",
    ChoiceOptions(FolderColor.entries - FolderColor.Default, color),
    row = { ChoiceRow(it.label, swatch = it) },
    onSelect = { picked -> if (picked != color) onPick(picked) },
    onDismiss = onDismiss,
    saveOnDone = SaveOnDone(),
    style = PickStyle.Check,
)
