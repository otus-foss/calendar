package com.otusfoss.calendar.feature.calendars.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/** What the Calendars page does. */
data class CalendarsActions(
    val onBack: () -> Unit,
    val onOpen: (CalendarKey) -> Unit,
    val onShownChange: (CalendarKey, Boolean) -> Unit,
    val onCreate: (AccountKey, String) -> Unit,
    val onRetry: () -> Unit,
    val onAccounts: () -> Unit,
    /** Imports calendars from a file; null where there is nothing to pick one with. */
    val onImport: (() -> Unit)? = null,
    /** Exports these calendars to a file; null where there is no way to save one. */
    val onExport: ((List<CalendarKey>) -> Unit)? = null,
)

/** What one calendar's page does. */
data class CalendarActions(
    val onBack: () -> Unit,
    val onRename: (CalendarKey, String) -> Unit,
    val onRecolor: (CalendarKey, FolderColor) -> Unit,
    val onShownChange: (CalendarKey, Boolean) -> Unit,
)
