package com.otusfoss.calendar.feature.calendars.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.components.NewCalendarSheet
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.ToggleSwitchButton
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.feedback.components.InfoStrip
import com.otusfoss.core.designsystem.shared.folders.elements.FolderColorSwatch
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes

/** What the Calendars page does. */
data class CalendarsActions(
    val onBack: () -> Unit,
    val onOpen: (CalendarKey) -> Unit,
    val onShownChange: (CalendarKey, Boolean) -> Unit,
    val onCreate: (AccountKey, String) -> Unit,
    val onRetry: () -> Unit,
    val onAccounts: () -> Unit,
)

/**
 * Every account's calendars, each with its switch, and New calendar while an account takes one.
 * [chosen] is the account the sidebar shows, which a new calendar goes into unless the user picks.
 */
@Composable
fun CalendarsScreen(
    content: CalendarsContent,
    actions: CalendarsActions,
    chosen: AccountKey? = null,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    val creatable = (content as? CalendarsContent.Listed)?.creatable.orEmpty()
    val footer: (@Composable ColumnScope.() -> Unit) = { NewCalendarBar { creating = true } }
    Subpage("Calendars", actions.onBack, footer = footer.takeIf { creatable.isNotEmpty() }) {
        when (content) {
            CalendarsContent.Reading -> Unit
            CalendarsContent.Loading -> LoadingCalendars()
            CalendarsContent.NoLogins -> NoLogins(actions.onAccounts)
            CalendarsContent.Empty -> NoCalendars()
            is CalendarsContent.Unreadable -> UnreadableCalendars(content.problem, actions)
            is CalendarsContent.Listed -> ListedCalendars(content, actions)
        }
    }
    if (creating && creatable.isNotEmpty()) {
        NewCalendarSheet(creatable, chosen, actions.onCreate, onDismiss = { creating = false })
    }
}

@Composable
private fun NewCalendarBar(onClick: () -> Unit) =
    ActionBar(BarAction(UiAction("New calendar", Res.drawable.symbol_add, onClick = onClick)))

@Composable
private fun LoadingCalendars() =
    EmptyState("Loading calendars", "Fetching calendars from your accounts.", Res.drawable.symbol_calendar_month)

@Composable
private fun NoLogins(onAccounts: () -> Unit) =
    EmptyState(
        "No calendars yet",
        "Connect a JMAP server to see its calendars.",
        Res.drawable.symbol_calendar_month,
        actionLabel = "Connect an account",
        onAction = onAccounts,
    )

@Composable
private fun NoCalendars() =
    EmptyState("No calendars yet", "Calendars on your server show up here.", Res.drawable.symbol_calendar_month)

@Composable
private fun UnreadableCalendars(
    problem: SyncProblem,
    actions: CalendarsActions,
) {
    val way = wayOut(problem, actions)
    EmptyState("Couldn't load calendars", reason(problem), Res.drawable.symbol_cloud_off, way.label, way.onClick)
}

@Composable
private fun ListedCalendars(
    content: CalendarsContent.Listed,
    actions: CalendarsActions,
) {
    content.problem?.let { problem ->
        content.unread.forEach { address ->
            InfoStrip(Res.drawable.symbol_cloud_off, "Couldn't load calendars", address, wayOut(problem, actions))
        }
    }
    content.accounts.forEach { account ->
        SettingsSection(account.name.takeIf { content.accounts.size > 1 }) {
            // A column of their own, so no hairline parts the first row from its title.
            Column { account.calendars.forEach { CalendarRow(it, actions) } }
        }
    }
}

@Composable
private fun CalendarRow(
    calendar: UserCalendar,
    actions: CalendarsActions,
) {
    SettingRow(calendar.name, { actions.onOpen(calendar.key) }, leading = { CalendarDot(calendar.color) }) {
        ToggleSwitchButton(calendar.shown, { actions.onShownChange(calendar.key, it) }, "Show ${calendar.name}")
    }
}

@Composable
private fun CalendarDot(color: String?) {
    Box(Modifier.size(Sizes.iconSize), contentAlignment = Alignment.Center) {
        FolderColorSwatch(FolderColor.nearest(color), size = Sizes.calendarDot)
    }
}

private fun reason(problem: SyncProblem): String =
    when (problem) {
        SyncProblem.Offline -> "Check your connection."
        SyncProblem.SignIn -> "A server no longer accepts your sign-in."
        SyncProblem.Server -> "A server answered with an error."
    }

/** Trying again doesn't help a refused sign-in, which the Accounts page does. */
private fun wayOut(
    problem: SyncProblem,
    actions: CalendarsActions,
): UiAction =
    if (problem == SyncProblem.SignIn) {
        UiAction("Open accounts", onClick = actions.onAccounts)
    } else {
        UiAction("Try again", onClick = actions.onRetry)
    }
