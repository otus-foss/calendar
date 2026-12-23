package com.otusfoss.calendar.feature.sidebar.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.events.presentation.counted
import com.otusfoss.core.designsystem.shared.overlays.components.ListSheet
import com.otusfoss.core.designsystem.shared.selection.components.ScopeOption
import com.otusfoss.core.designsystem.shared.selection.components.ScopeRow

/** Picks whose calendars the app shows: every account, or one. It stays open, so the choice shows. */
@Composable
internal fun AccountScopeSheet(
    content: SidebarContent,
    chosen: AccountKey?,
    onPick: (AccountKey?) -> Unit,
    onDismiss: () -> Unit,
) {
    val accounts = content.accounts
    ListSheet("Show calendars from", onDismiss) {
        ScopeRow(
            ScopeOption(
                "All calendars",
                accounts.mapNotNull { content.avatars[it.key] },
                subtitle = "${counted(accounts.size, "account")} · ${calendarCount(accounts)}",
            ),
            chosen = chosen == null,
            onClick = { onPick(null) },
        )
        accounts.forEach { account ->
            ScopeRow(
                ScopeOption(account.name, listOfNotNull(content.avatars[account.key]), calendarCount(listOf(account))),
                chosen = chosen == account.key,
                onClick = { onPick(account.key) },
            )
        }
    }
}

private fun calendarCount(accounts: List<CalendarAccount>): String =
    counted(accounts.sumOf { it.calendars.size }, "calendar")
