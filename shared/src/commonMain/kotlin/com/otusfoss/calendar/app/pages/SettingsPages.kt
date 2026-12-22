package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.accounts.domain.ConnectedAccount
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
            description = accountsSummary(context.states.accounts.accounts),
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

/** The first account's address, and how many accounts there are besides it. */
private fun accountsSummary(accounts: List<ConnectedAccount>): String {
    val first = accounts.firstOrNull() ?: return "Connect a JMAP server"
    return if (accounts.size == 1) first.username else "${first.username} and ${accounts.size - 1} more"
}
