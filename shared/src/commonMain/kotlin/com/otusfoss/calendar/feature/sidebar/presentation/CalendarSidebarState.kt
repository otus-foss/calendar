package com.otusfoss.calendar.feature.sidebar.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.events.domain.Invitation

/** What the sidebar lists of [accounts] when the user chose [choice], or null for every account. */
class CalendarSidebarState(
    accounts: List<CalendarAccount>,
    choice: AccountKey?,
) {
    /** Whether there is anything to switch between. */
    val picks: Boolean = accounts.size > 1

    /** The one account on show; null for every account, which a single account always is. */
    val chosen: CalendarAccount? = accounts.takeIf { picks }?.firstOrNull { it.key == choice }

    val title: String = chosen?.name ?: "All calendars"

    val listed: List<CalendarAccount> = chosen?.let(::listOf) ?: accounts

    /** Whether each account's calendars stand under its name. */
    val captioned: Boolean = listed.size > 1

    /** The pending invitations of the listed accounts, as the Invitations card counts them; null for none. */
    fun invitationBadge(pending: List<Invitation>): String? =
        pending
            .count { chosen == null || it.event.occurrence.calendar.account == chosen.key }
            .takeIf { it > 0 }
            ?.toString()
}
