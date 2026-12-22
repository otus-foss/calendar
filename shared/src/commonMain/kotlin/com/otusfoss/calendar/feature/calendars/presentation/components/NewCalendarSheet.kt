package com.otusfoss.calendar.feature.calendars.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.readAccount
import com.otusfoss.calendar.core.calendars.domain.saved
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens

private val PickedAccount =
    listSaver<AccountKey, String>(save = { it.saved() }, restore = { it.iterator().readAccount() })

/**
 * Names a new calendar for one of [accounts]. With several, a row picks which, starting with
 * [initial] when it is among them.
 */
@Composable
internal fun NewCalendarSheet(
    accounts: List<CalendarAccount>,
    initial: AccountKey?,
    onCreate: (AccountKey, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    // The account itself, since a sync can reorder the list under the sheet.
    var picked by rememberSaveable(stateSaver = PickedAccount) { mutableStateOf(initial ?: accounts.first().key) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val account = accounts.firstOrNull { it.key == picked } ?: accounts.first()
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    val create =
        UiAction("Create", enabled = name.isNotBlank()) {
            onCreate(account.key, name)
            onDismiss()
        }
    SheetFrame("New calendar", onDismiss, done = create, doneIcon = null) {
        Column(Modifier.padding(bottom = SheetTokens.inset)) {
            InputField("Name", name, { name = it }, Modifier.sheetInset().focusRequester(focus))
            if (accounts.size > 1) AccountRow(account.name, onClick = { picking = true })
        }
        if (picking) AccountSheet(accounts, account.key, { picked = it }, onDismiss = { picking = false })
    }
}

/** Alone in its column, so no hairline parts it from the name field's own border. */
@Composable
private fun AccountRow(
    name: String,
    onClick: () -> Unit,
) = Column(Modifier.sheetRowInset()) { SettingRow("Account", onClick) { ValueButton(name) } }

@Composable
private fun AccountSheet(
    accounts: List<CalendarAccount>,
    picked: AccountKey,
    onPick: (AccountKey) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceSheet(
    "Account",
    ChoiceOptions(accounts.map { it.key }, picked),
    row = { key -> ChoiceRow(accounts.first { it.key == key }.name) },
    onSelect = onPick,
    onDismiss = onDismiss,
    saveOnDone = SaveOnDone(),
    style = PickStyle.Check,
)
