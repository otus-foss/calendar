package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_account_circle
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.resources.symbol_palette
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow

/** Settings, to which package F4 adds the default calendar and the reminder. */
@Composable
internal fun SettingsPage(context: PageContext) {
    val navigation = context.navigation
    Subpage("Settings", { navigation.back(CalendarPage.Settings) }) {
        SettingPageRow(
            "Accounts",
            { navigation.go(CalendarPage.Accounts) },
            description = accountsSummary(context.states.accounts),
            icon = Res.drawable.symbol_account_circle,
        )
        SettingPageRow(
            "Calendars",
            { navigation.go(CalendarPage.Calendars) },
            icon = Res.drawable.symbol_calendar_month,
        )
        SettingPageRow(
            "Appearance",
            { navigation.go(CalendarPage.Appearance) },
            description = "Theme, font, dates, and animations",
            icon = Res.drawable.symbol_palette,
        )
    }
}

/** The first account's address and how many there are besides it, or a blank line until the accounts have loaded. */
private fun accountsSummary(state: AccountsState): String {
    val addresses = state.accounts.map { it.username }
    return when {
        state.loading -> ""
        addresses.isEmpty() -> "Connect a JMAP server"
        addresses.size == 1 -> addresses.single()
        else -> "${addresses.first()} and ${addresses.size - 1} more"
    }
}
