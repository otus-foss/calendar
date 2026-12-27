package com.otusfoss.calendar.feature.sidebar.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.events.domain.Invitation

/** What the sidebar lists of [accounts] when the user chose [choice], or null for every account. */
class CalendarSidebarState(
    accounts: List<CalendarAccount>,
    choice: AccountKey?,
) {
    /**
     * Whether the chosen account is none of those here, such as one the device could not read. The
     * pages show nothing of the others then, until the user switches or it is back.
     */
    private val missing = choice != null && accounts.isNotEmpty() && accounts.none { it.key == choice }

    /** Whether there is anything to switch between. */
    val picks: Boolean = accounts.size > 1 || missing

    /** The one account on show; null for every account, which a single account always is. */
    val chosen: CalendarAccount? = accounts.takeIf { picks }?.firstOrNull { it.key == choice }

    val title: String = chosen?.name ?: if (missing) "None" else "All calendars"

    val listed: List<CalendarAccount> = chosen?.let(::listOf) ?: accounts.takeUnless { missing }.orEmpty()

    /** Whether each account's calendars stand under its name. */
    val captioned: Boolean = listed.size > 1

    /**
     * The number beside Invitations, null for none. It counts every account, chosen or not, as
     * the page behind it lists them all.
     */
    fun invitationCount(pending: List<Invitation>): String? = pending.size.takeIf { it > 0 }?.toString()
}
