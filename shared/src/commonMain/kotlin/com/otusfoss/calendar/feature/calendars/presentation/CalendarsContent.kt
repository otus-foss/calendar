package com.otusfoss.calendar.feature.calendars.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.calendars.domain.takesImports
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.core.accounts.domain.ConnectedAccount

/** What the Calendars page shows of what the app knows so far. */
sealed interface CalendarsContent {
    /** The accounts that were read, also one without calendars. */
    val accounts: List<CalendarAccount> get() = emptyList()

    /** Where a new calendar can go. */
    val creatable: List<CalendarAccount> get() = accounts.filter { it.mayCreateCalendar }

    /** Whether some account takes events from a file. */
    val importable: Boolean get() = accounts.any { it.takesImports }

    /** The logins or the device's copy of the calendars are still being read. */
    data object Reading : CalendarsContent

    /** Calendars are on their way from the servers. */
    data object Loading : CalendarsContent

    data object NoLogins : CalendarsContent

    /** Every login was read and none holds a calendar. The first one can go into [accounts]. */
    data class Empty(
        override val accounts: List<CalendarAccount> = emptyList(),
    ) : CalendarsContent

    /** There are logins, and no calendar of any of them could be read. */
    data class Unreadable(
        val problem: SyncProblem,
    ) : CalendarsContent

    /** [accounts] with their calendars, and [unread], the addresses whose calendars [problem] kept away. */
    data class Listed(
        override val accounts: List<CalendarAccount>,
        val unread: List<String> = emptyList(),
        val problem: SyncProblem? = null,
    ) : CalendarsContent
}

/** What to show for [accounts] of calendars, null while unread, [logins], likewise, and [sync]. */
fun calendarsContent(
    accounts: List<CalendarAccount>?,
    logins: List<ConnectedAccount>?,
    sync: SyncStatus,
): CalendarsContent {
    if (accounts == null || logins == null) return CalendarsContent.Reading
    // It stays while a sync runs, as one does every half a minute, so nothing flashes.
    val problem = sync.problem
    return when {
        accounts.calendars.isNotEmpty() -> listed(accounts, logins, problem)
        logins.isEmpty() && problem != SyncProblem.Accounts -> CalendarsContent.NoLogins
        problem != null -> CalendarsContent.Unreadable(problem)
        sync.running || !sync.loaded -> CalendarsContent.Loading
        else -> CalendarsContent.Empty(accounts)
    }
}

private fun listed(
    accounts: List<CalendarAccount>,
    logins: List<ConnectedAccount>,
    problem: SyncProblem?,
): CalendarsContent.Listed {
    if (problem == null) return CalendarsContent.Listed(accounts)
    val unread = logins.filter { login -> accounts.none { it.key.loginId == login.id } }
    return CalendarsContent.Listed(accounts, unread.map { it.username }, problem)
}
