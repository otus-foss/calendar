package com.otusfoss.calendar.feature.settings.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.defaultCalendar
import com.otusfoss.calendar.core.calendars.presentation.components.CalendarPickSheet
import com.otusfoss.calendar.core.events.presentation.components.ReminderSheet
import com.otusfoss.calendar.core.events.presentation.formatReminders
import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.feature.settings.presentation.accountsSummary
import com.otusfoss.calendar.feature.settings.presentation.calendarsSummary
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_account_circle
import com.otusfoss.core.designsystem.resources.symbol_block
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.resources.symbol_group
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_palette
import com.otusfoss.core.designsystem.resources.symbol_workspace_premium
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingPageRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.shared.settings.components.settingGroupGap
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.settings.presentation.screens.CHANGELOG_TITLE
import com.otusfoss.core.settings.presentation.screens.CONTRIBUTORS_TITLE
import com.otusfoss.core.settings.presentation.screens.LICENSE_SUMMARY
import com.otusfoss.core.settings.presentation.screens.LICENSE_TITLE
import kotlin.time.Duration

/** What Settings shows. [logins] and [accounts] are null until they are read. */
data class SettingsContent(
    val logins: List<ConnectedAccount>?,
    val accounts: List<CalendarAccount>?,
    val settings: CalendarSettings,
    /** Whether the device keeps reminders from showing. */
    val notificationsOff: Boolean = false,
)

/** What Settings does. */
data class SettingsActions(
    val onBack: () -> Unit,
    val onAccounts: () -> Unit,
    val onCalendars: () -> Unit,
    val onShowDeclined: (Boolean) -> Unit,
    val onDefaultCalendar: (CalendarKey) -> Unit,
    val onReminder: (List<Duration>) -> Unit,
    val onAppearance: () -> Unit,
    val onChangelog: () -> Unit,
    val onContributors: () -> Unit,
    val onLicense: () -> Unit,
)

@Composable
fun CalendarSettingsScreen(
    content: SettingsContent,
    actions: SettingsActions,
) {
    Subpage("Settings", actions.onBack) {
        Column {
            SettingPageRow(
                "Accounts",
                actions.onAccounts,
                description = accountsSummary(content.logins),
                icon = Res.drawable.symbol_account_circle,
            )
            SettingPageRow(
                "Calendars",
                actions.onCalendars,
                description = calendarsSummary(content.accounts),
                icon = Res.drawable.symbol_calendar_month,
            )
            SettingToggleRow(
                "Show declined events",
                content.settings.showsDeclined,
                actions.onShowDeclined,
                icon = Res.drawable.symbol_block,
            )
            DefaultCalendarRow(content, actions.onDefaultCalendar)
            ReminderRow(content, actions.onReminder)
            SettingPageRow(
                "Appearance",
                actions.onAppearance,
                description = "Theme, font, dates, and animations",
                icon = Res.drawable.symbol_palette,
            )
            SettingPageRow(
                CHANGELOG_TITLE,
                actions.onChangelog,
                Modifier.settingGroupGap(),
                icon = Res.drawable.symbol_newspaper,
            )
            SettingPageRow(CONTRIBUTORS_TITLE, actions.onContributors, icon = Res.drawable.symbol_group)
            SettingPageRow(
                LICENSE_TITLE,
                actions.onLicense,
                description = LICENSE_SUMMARY,
                icon = Res.drawable.symbol_workspace_premium,
            )
        }
    }
}

/** Where new events go, which opens the calendars that take events. Without one it only names itself. */
@Composable
private fun DefaultCalendarRow(
    content: SettingsContent,
    onPick: (CalendarKey) -> Unit,
) {
    val accounts = content.accounts.orEmpty()
    val calendar = accounts.defaultCalendar(content.settings.defaultCalendar)
    var picking by rememberSaveable { mutableStateOf(false) }
    val open = { picking = true }
    SettingRow(
        "Default calendar",
        open.takeIf { calendar != null },
        description = "For new events",
        icon = Res.drawable.symbol_event,
    ) { if (calendar != null) ValueButton(calendar.name) }
    if (picking && calendar != null) {
        CalendarPickSheet("Default calendar", accounts, calendar.key, onPick, onDismiss = { picking = false })
    }
}

@Composable
private fun ReminderRow(
    content: SettingsContent,
    onPick: (List<Duration>) -> Unit,
) {
    val reminders = listOfNotNull(content.settings.reminder)
    var picking by rememberSaveable { mutableStateOf(false) }
    SettingRow(
        "Reminder",
        { picking = true },
        description = if (content.notificationsOff) "Notifications are off" else "For new events",
        icon = Res.drawable.symbol_notifications,
    ) { ValueButton(formatReminders(reminders)) }
    if (picking) ReminderSheet(reminders, onPick, onDismiss = { picking = false })
}
