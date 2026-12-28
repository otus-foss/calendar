package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.feature.calendars.presentation.CalendarActions
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsActions
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsState
import com.otusfoss.calendar.feature.calendars.presentation.calendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.screens.CalendarScreen
import com.otusfoss.calendar.feature.calendars.presentation.screens.CalendarsScreen
import kotlinx.coroutines.launch

/** Every account's calendars. */
@Composable
internal fun CalendarsPage(context: PageContext) {
    val states = context.states
    val navigation = context.navigation
    val accounts by states.services.calendars.accounts
        .collectAsState()
    val sync by states.services.sync.status
        .collectAsState()
    val state = CalendarsState(states.services.calendars, states.services.changes)
    val logins = states.accounts.accounts.takeUnless { states.accounts.loading }
    // Accounts that could not be read are not the same as none, also before a sync says so.
    val unread = states.accounts.storageError != null && logins?.isEmpty() == true
    CalendarsScreen(
        calendarsContent(accounts, logins, if (unread) sync.copy(problem = SyncProblem.Accounts) else sync),
        CalendarsActions(
            onBack = { navigation.back(CalendarPage.Calendars) },
            onOpen = { navigation.go(CalendarPage.Calendar(it)) },
            onShownChange = state::setShown,
            onCreate = state::create,
            onRetry = { states.services.work.launch { states.services.sync.refresh() } },
            onAccounts = { navigation.go(CalendarPage.Accounts) },
            onImport = states.services.imports.pick,
            onExport = states.services.exports.export,
        ),
        chosen = states.chosenAccount,
    )
}

/** One calendar's name, color, and visibility. */
@Composable
internal fun CalendarDetailPage(
    page: CalendarPage.Calendar,
    context: PageContext,
) {
    val states = context.states
    val accounts by states.services.calendars.accounts
        .collectAsState()
    val state = CalendarsState(states.services.calendars, states.services.changes)
    CalendarScreen(
        accounts,
        page.key,
        CalendarActions(
            onBack = { context.navigation.back(page) },
            onRename = state::rename,
            onRecolor = state::recolor,
            onShownChange = state::setShown,
        ),
    )
}
