package com.otusfoss.calendar.core.calendars.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton

/**
 * A sheet's row with the account it works on, or none once that is gone. It is alone in its column,
 * so no hairline parts it from what is above.
 */
@Composable
internal fun AccountPickRow(
    name: String?,
    onClick: () -> Unit,
) = Column(Modifier.sheetRowInset()) { SettingRow("Account", onClick) { ValueButton(name ?: "None") } }

@Composable
internal fun AccountPickSheet(
    accounts: List<CalendarAccount>,
    picked: AccountKey?,
    onPick: (AccountKey) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceSheet(
    "Account",
    ChoiceOptions(accounts.map { it.key }, picked),
    row = { key -> ChoiceRow(accounts.first { it.key == key }.name) },
    onSelect = { key -> key?.let(onPick) },
    onDismiss = onDismiss,
    saveOnDone = SaveOnDone(),
)
