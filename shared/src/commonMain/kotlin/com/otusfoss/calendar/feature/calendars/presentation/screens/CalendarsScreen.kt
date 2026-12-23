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
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsActions
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.components.LoadingCalendars
import com.otusfoss.calendar.feature.calendars.presentation.components.NewCalendarSheet
import com.otusfoss.calendar.feature.calendars.presentation.components.NoCalendars
import com.otusfoss.calendar.feature.calendars.presentation.components.NoLogins
import com.otusfoss.calendar.feature.calendars.presentation.components.UnreadAccounts
import com.otusfoss.calendar.feature.calendars.presentation.components.UnreadableCalendars
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_download
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.controls.elements.ToggleSwitchButton
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.folders.elements.FolderColorSwatch
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes

/**
 * Every account's calendars, each with its switch, and New calendar while an account takes one.
 * The header's button imports calendars from a file. [chosen] is the account the sidebar shows, which a
 * new calendar goes into unless the user picks.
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
    val import =
        actions.onImport
            ?.takeIf { (content as? CalendarsContent.Listed)?.importable == true }
    Subpage(
        "Calendars",
        actions.onBack,
        footer = footer.takeIf { creatable.isNotEmpty() },
        action = import?.let { { ImportButton(it) } },
    ) {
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
private fun ImportButton(onClick: () -> Unit) =
    IconButton("Import from a file", onClick, look = IconButtonLook.Bare) { Symbol(Res.drawable.symbol_download) }

@Composable
private fun NewCalendarBar(onClick: () -> Unit) =
    ActionBar(BarAction(UiAction("New calendar", Res.drawable.symbol_add, onClick = onClick)))

@Composable
private fun ListedCalendars(
    content: CalendarsContent.Listed,
    actions: CalendarsActions,
) {
    content.problem?.let { problem -> UnreadAccounts(content.unread, problem, actions) }
    val only = content.accounts.singleOrNull()
    if (only == null) {
        content.accounts.forEach { SettingsSection(it.name) { CalendarRows(it, actions) } }
    } else {
        CalendarRows(only, actions)
    }
}

/** A column of their own, so no hairline parts the first row from its title. */
@Composable
private fun CalendarRows(
    account: CalendarAccount,
    actions: CalendarsActions,
) = Column { account.calendars.forEach { CalendarRow(it, actions) } }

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
