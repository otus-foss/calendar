package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.feature.settings.presentation.SettingsState
import com.otusfoss.calendar.feature.settings.presentation.screens.CalendarSettingsScreen
import com.otusfoss.calendar.feature.settings.presentation.screens.SettingsActions
import com.otusfoss.calendar.feature.settings.presentation.screens.SettingsContent
import com.otusfoss.core.settings.presentation.screens.ContributorsScreen

/** Accounts, calendars, what new events start with, and the look. */
@Composable
internal fun SettingsPage(context: PageContext) {
    val states = context.states
    val navigation = context.navigation
    val accounts by states.services.calendars.accounts
        .collectAsState()
    val settings by states.services.settings.settings
        .collectAsState()
    val notificationsOff by states.services.notifications.off
        .collectAsState()
    val state = SettingsState(states.services.settings, states.services.defaultCalendar, states.services.changes)
    val logins = states.accounts.accounts.takeUnless { states.accounts.loading }
    CalendarSettingsScreen(
        SettingsContent(logins, accounts, settings, notificationsOff),
        SettingsActions(
            onBack = { navigation.back(CalendarPage.Settings) },
            onAccounts = { navigation.go(CalendarPage.Accounts) },
            onCalendars = { navigation.go(CalendarPage.Calendars) },
            onShowDeclined = state::showDeclined,
            onDefaultCalendar = state::makeDefault,
            onReminder = state::setReminder,
            onAppearance = { navigation.go(CalendarPage.Appearance) },
            onContributors = { navigation.go(CalendarPage.Contributors) },
        ),
    )
}

/** Who contributed to Otus, the suite's shared page. */
@Composable
internal fun ContributorsPage(context: PageContext) {
    ContributorsScreen(
        context.states.services.contributors,
        onBack = { context.navigation.back(CalendarPage.Contributors) },
    )
}
