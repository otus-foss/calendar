package com.otusfoss.calendar.feature.imports.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.calendars.presentation.components.AccountPickRow
import com.otusfoss.calendar.core.calendars.presentation.components.AccountPickSheet
import com.otusfoss.calendar.feature.imports.domain.ImportTarget
import com.otusfoss.calendar.feature.imports.domain.PlannedFile
import com.otusfoss.calendar.feature.imports.domain.importTargets
import com.otusfoss.calendar.feature.imports.domain.plannedImport
import com.otusfoss.calendar.feature.imports.domain.ready
import com.otusfoss.calendar.feature.imports.presentation.ImportActions
import com.otusfoss.calendar.feature.imports.presentation.ImportDraft
import com.otusfoss.calendar.feature.imports.presentation.detail
import com.otusfoss.calendar.feature.imports.presentation.label
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens

/**
 * Says what each file of [draft] holds and where it goes. With several [accounts], which all take
 * events, a row picks the one to import into, starting with [initial], else the first. When that one
 * or a calendar the user picked is gone, the import waits for another choice.
 */
@Composable
fun ImportSheet(
    draft: ImportDraft,
    accounts: List<CalendarAccount>,
    initial: AccountKey?,
    actions: ImportActions,
) {
    val wanted = draft.account ?: initial ?: accounts.first().key
    LaunchedEffect(draft) { draft.account = wanted }
    val account = accounts.firstOrNull { it.key == wanted }
    val known = remember(draft, wanted) { actions.knownUids(wanted) }
    val files = plannedImport(draft.files, account, known, draft.targets)
    var choosing by remember(draft) { mutableStateOf<PlannedFile?>(null) }
    var pickingAccount by remember(draft) { mutableStateOf(false) }
    val import =
        UiAction("Import", enabled = files.ready) { actions.onImport(wanted, files) }
    SheetFrame("Import calendars", actions.onDismiss, done = import) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(bottom = SheetTokens.inset),
        ) {
            Column(Modifier.sheetRowInset()) {
                files.forEach { planned ->
                    // Where a file goes can only be chosen once the account is.
                    FileRow(planned, account) { if (account == null) pickingAccount = true else choosing = planned }
                }
            }
            if (accounts.size > 1 || account == null) AccountPickRow(account?.name) { pickingAccount = true }
        }
        val planned = choosing
        if (planned != null && account != null) {
            TargetSheet(planned, account, { draft.targets[planned.file] = it }, onDismiss = { choosing = null })
        }
        if (pickingAccount) {
            AccountPickSheet(accounts, account?.key, { draft.account = it }, onDismiss = { pickingAccount = false })
        }
    }
}

/** A file whose events are all there has nothing to choose. */
@Composable
private fun FileRow(
    planned: PlannedFile,
    account: CalendarAccount?,
    onClick: () -> Unit,
) = SettingRow(
    planned.file.name,
    onClick.takeIf { planned.fresh.isNotEmpty() },
    description = planned.detail,
) { ValueButton(planned.target.label(account)) }

@Composable
private fun TargetSheet(
    planned: PlannedFile,
    account: CalendarAccount,
    onPick: (ImportTarget) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceSheet(
    planned.file.name,
    ChoiceOptions(account.importTargets + ImportTarget.Nowhere, planned.target),
    row = { target -> ChoiceRow(target.label(account), swatch = target.swatch(account)) },
    onSelect = { target -> if (target != ImportTarget.Unset) onPick(target) },
    onDismiss = onDismiss,
    saveOnDone = SaveOnDone(),
)

/** The dot of a calendar that is there already. */
private fun ImportTarget.swatch(account: CalendarAccount): FolderColor? =
    (this as? ImportTarget.Existing)?.let { FolderColor.nearest(listOf(account).find(it.calendar)?.color) }
