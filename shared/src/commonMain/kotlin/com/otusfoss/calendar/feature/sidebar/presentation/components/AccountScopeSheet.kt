package com.otusfoss.calendar.feature.sidebar.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.events.presentation.counted
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet

/** Picks whose calendars the app shows: every account, which is null, or one. It stays open, so the choice shows. */
@Composable
internal fun AccountScopeSheet(
    content: SidebarContent,
    chosen: AccountKey?,
    onPick: (AccountKey?) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceSheet(
    "Show calendars from",
    ChoiceOptions(listOf(null) + content.accounts.map { it.key }, chosen),
    row = { key -> content.scopeRow(key) },
    onSelect = onPick,
    onDismiss = onDismiss,
)

private fun SidebarContent.scopeRow(key: AccountKey?): ChoiceRow {
    val covered = accounts.filter { key == null || it.key == key }
    val calendars = calendarCount(covered)
    return ChoiceRow(
        if (key == null) "All calendars" else covered.first().name,
        if (key == null) "${counted(accounts.size, "account")} · $calendars" else calendars,
        avatars = covered.mapNotNull { avatars[it.key] },
    )
}

private fun calendarCount(accounts: List<CalendarAccount>): String =
    counted(accounts.sumOf { it.calendars.size }, "calendar")
