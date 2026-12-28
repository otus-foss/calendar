package com.otusfoss.calendar.feature.calendars.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsActions
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.rows.elements.RowButton
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow

@Composable
internal fun LoadingCalendars() =
    EmptyState("Loading calendars", "Fetching calendars from your accounts.", Res.drawable.symbol_calendar_month)

@Composable
internal fun NoLogins(onAccounts: () -> Unit) =
    EmptyState(
        "No calendars yet",
        "Connect a JMAP server to see its calendars.",
        Res.drawable.symbol_calendar_month,
        actionLabel = "Connect an account",
        onAction = onAccounts,
    )

/** The accounts hold no calendar. [onImport] brings the first ones from a file; null where none can. */
@Composable
internal fun NoCalendars(onImport: (() -> Unit)?) {
    val title = "No calendars yet"
    val symbol = Res.drawable.symbol_calendar_month
    if (onImport == null) {
        EmptyState(title, "Calendars on your server show up here.", symbol)
    } else {
        EmptyState(title, "Bring yours from Google, Apple, or Outlook.", symbol, "Import calendars", onImport)
    }
}

@Composable
internal fun UnreadableCalendars(
    problem: SyncProblem,
    actions: CalendarsActions,
) {
    val way = wayOut(problem, actions)
    EmptyState("Couldn't load calendars", reason(problem), Res.drawable.symbol_cloud_off, way.label, way.onClick)
}

/** Names each address whose calendars are missing, over the calendars that could be read. */
@Composable
internal fun UnreadAccounts(
    addresses: List<String>,
    problem: SyncProblem,
    actions: CalendarsActions,
) = addresses.forEach { address ->
    val way = wayOut(problem, actions)
    SettingRow(
        "Couldn't load calendars",
        onClick = null,
        description = address,
        icon = Res.drawable.symbol_cloud_off,
    ) { RowButton(way.label, way.onClick) }
}

private fun reason(problem: SyncProblem): String =
    when (problem) {
        SyncProblem.Offline -> "Check your connection."
        SyncProblem.SignIn -> "A server no longer accepts your sign-in."
        SyncProblem.Server -> "A server answered with an error."
        SyncProblem.Accounts -> "Couldn't load saved accounts."
    }

/** Trying again doesn't help a refused sign-in or unread accounts, which the Accounts page does. */
private fun wayOut(
    problem: SyncProblem,
    actions: CalendarsActions,
): UiAction =
    if (problem == SyncProblem.SignIn || problem == SyncProblem.Accounts) {
        UiAction("Open accounts", onClick = actions.onAccounts)
    } else {
        UiAction("Try again", onClick = actions.onRetry)
    }
