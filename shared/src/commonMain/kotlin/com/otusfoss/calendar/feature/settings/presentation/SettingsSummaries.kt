package com.otusfoss.calendar.feature.settings.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.events.presentation.counted
import com.otusfoss.core.accounts.domain.ConnectedAccount

/** The first login's address and how many there are besides it; a blank line until [logins] are read. */
fun accountsSummary(logins: List<ConnectedAccount>?): String =
    when {
        logins == null -> ""
        logins.isEmpty() -> "Connect a JMAP server"
        logins.size == 1 -> logins.single().username
        else -> "${logins.first().username} and ${logins.size - 1} more"
    }

/** How many calendars show their events; a blank line until [accounts] are read. */
fun calendarsSummary(accounts: List<CalendarAccount>?): String {
    val calendars = accounts?.calendars ?: return ""
    val shown = calendars.count { it.shown }
    return when {
        calendars.isEmpty() -> "No calendars yet"
        shown == 0 -> "No calendars shown"
        else -> "${counted(shown, "calendar")} shown"
    }
}
