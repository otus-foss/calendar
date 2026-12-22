package com.otusfoss.calendar.feature.calendars.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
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
    var picked by rememberSaveable { mutableIntStateOf(accounts.indexOfFirst { it.key == initial }.coerceAtLeast(0)) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val account = accounts.getOrElse(picked) { accounts.first() }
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
        if (picking) AccountSheet(accounts, picked, { picked = it }, onDismiss = { picking = false })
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
    picked: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceSheet(
    "Account",
    ChoiceOptions(accounts.indices.toList(), picked),
    row = { ChoiceRow(accounts[it].name) },
    onSelect = onPick,
    onDismiss = onDismiss,
    saveOnDone = SaveOnDone(),
    style = PickStyle.Check,
)
