package com.otusfoss.calendar.feature.calendars.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.readAccount
import com.otusfoss.calendar.core.calendars.domain.saved
import com.otusfoss.calendar.core.calendars.presentation.components.AccountPickRow
import com.otusfoss.calendar.core.calendars.presentation.components.AccountPickSheet
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetFieldInset
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens

private val PickedAccount =
    listSaver<AccountKey, String>(save = { it.saved() }, restore = { it.iterator().readAccount() })

/**
 * Names a new calendar for one of [accounts]. With several, a row picks which, starting with
 * [initial], else the first. When that one is gone, the user picks again.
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
    val account = accounts.firstOrNull { it.key == picked }
    val create =
        UiAction("Create", enabled = account != null && name.isNotBlank()) {
            onCreate(picked, name)
            onDismiss()
        }
    SheetFrame("New calendar", onDismiss, done = create) {
        Column(Modifier.padding(bottom = SheetTokens.inset)) {
            InputField("Name", name, { name = it }, Modifier.sheetFieldInset(), startsFocused = true)
            if (accounts.size > 1 || account == null) AccountPickRow(account?.name, onClick = { picking = true })
        }
        if (picking) AccountPickSheet(accounts, account?.key, { picked = it }, onDismiss = { picking = false })
    }
}
