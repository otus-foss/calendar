package com.otusfoss.calendar.feature.calendars.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.calendars.domain.startingWith
import com.otusfoss.calendar.core.calendars.domain.withCalendars
import com.otusfoss.calendar.core.calendars.presentation.components.CalendarsTickSheet
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsActions
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.components.CalendarsBar
import com.otusfoss.calendar.feature.calendars.presentation.components.LoadingCalendars
import com.otusfoss.calendar.feature.calendars.presentation.components.NewCalendarSheet
import com.otusfoss.calendar.feature.calendars.presentation.components.NoCalendars
import com.otusfoss.calendar.feature.calendars.presentation.components.NoLogins
import com.otusfoss.calendar.feature.calendars.presentation.components.UnreadAccounts
import com.otusfoss.calendar.feature.calendars.presentation.components.UnreadableCalendars
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_download
import com.otusfoss.core.designsystem.resources.symbol_upload
import com.otusfoss.core.designsystem.shared.controls.elements.ToggleSwitchButton
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.folders.elements.FolderColorSwatch
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.components.SettingsSection
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes

/**
 * Every account's calendars, each with its switch. The bar makes a new calendar, and imports and
 * exports them as files, each while it can. Without any calendar, the page itself offers the import.
 * [chosen] is the account the sidebar shows, which a new calendar goes into unless the user picks.
 */
@Composable
fun CalendarsScreen(
    content: CalendarsContent,
    actions: CalendarsActions,
    chosen: AccountKey? = null,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    val usable = actions.copy(onImport = actions.onImport.takeIf { content.importable })
    val bar = barActions(content, usable, onNew = { creating = true }, onExport = { exporting = true })
    val footer: (@Composable ColumnScope.() -> Unit) = { CalendarsBar(bar) }
    val listed = content is CalendarsContent.Listed
    Subpage(
        "Calendars",
        actions.onBack,
        footer = footer.takeIf { bar.isNotEmpty() },
        // What stands in for the list rests in the middle of the page.
        scrolls = listed,
    ) {
        when (content) {
            CalendarsContent.Reading -> Unit
            CalendarsContent.Loading -> LoadingCalendars()
            CalendarsContent.NoLogins -> NoLogins(actions.onAccounts)
            is CalendarsContent.Empty -> NoCalendars(usable.onImport)
            is CalendarsContent.Unreadable -> UnreadableCalendars(content.problem, actions)
            is CalendarsContent.Listed -> ListedCalendars(content, actions)
        }
    }
    if (creating && content.creatable.isNotEmpty()) {
        val initial = content.creatable.startingWith(chosen, content.accounts)
        NewCalendarSheet(content.creatable, initial, actions.onCreate, onDismiss = { creating = false })
    }
    if (exporting && listed) {
        ExportSheet(content.accounts.withCalendars, actions.onExport, onDismiss = { exporting = false })
    }
}

/** What the page can do now, with what fills the bar first. */
private fun barActions(
    content: CalendarsContent,
    actions: CalendarsActions,
    onNew: () -> Unit,
    onExport: () -> Unit,
): List<UiAction> {
    val new = UiAction("New calendar", Res.drawable.symbol_add, onClick = onNew)
    val files =
        listOfNotNull(
            actions.onImport?.let { UiAction("Import", Res.drawable.symbol_download, onClick = it) },
            actions.onExport?.let { UiAction("Export", Res.drawable.symbol_upload, onClick = onExport) },
        )
    return listOfNotNull(new.takeIf { content.creatable.isNotEmpty() }) +
        files.takeIf { content is CalendarsContent.Listed }.orEmpty()
}

/** Every calendar is ticked at first, since a full copy is what most people want. */
@Composable
private fun ExportSheet(
    accounts: List<CalendarAccount>,
    onExport: ((List<CalendarKey>) -> Unit)?,
    onDismiss: () -> Unit,
) = CalendarsTickSheet(
    "Export calendars",
    accounts,
    initial = accounts.calendars.map { it.key },
    onDone = { chosen ->
        onDismiss()
        if (chosen.isNotEmpty()) onExport?.invoke(chosen)
    },
    onDismiss = onDismiss,
    done = "Export",
    needsOne = true,
)

@Composable
private fun ListedCalendars(
    content: CalendarsContent.Listed,
    actions: CalendarsActions,
) {
    content.problem?.let { problem -> UnreadAccounts(content.unread, problem, actions) }
    val filled = content.accounts.withCalendars
    val only = filled.singleOrNull()
    if (only == null) {
        filled.forEach { SettingsSection(it.name) { CalendarRows(it, actions) } }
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
    SettingRow(
        calendar.name,
        { actions.onOpen(calendar.key) },
        leading = { FolderColorSwatch(FolderColor.nearest(calendar.color), size = Sizes.calendarDot) },
    ) {
        ToggleSwitchButton(calendar.shown, { actions.onShownChange(calendar.key, it) }, "Show ${calendar.name}")
    }
}
