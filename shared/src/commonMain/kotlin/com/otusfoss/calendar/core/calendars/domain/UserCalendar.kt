package com.otusfoss.calendar.core.calendars.domain

/** A server account that holds calendars, reached through a saved login. One login can reach several. */
data class AccountKey(
    val loginId: String,
    val accountId: String,
)

/** One calendar. Its [id] only means something within its [account]. */
data class CalendarKey(
    val account: AccountKey,
    val id: String,
)

/** A calendar as the user has it. */
data class UserCalendar(
    val key: CalendarKey,
    val name: String,
    /** A CSS color, such as `#3d6fe3` or `teal`; null when the user picked none. */
    val color: String? = null,
    /** Whether its events show in the views. */
    val shown: Boolean = true,
    /** Whether its account puts new events here when nothing else decides. */
    val accountDefault: Boolean = false,
    val access: CalendarAccess = CalendarAccess.Full,
    /** Whether making it the default still waits for the server, which may turn it down. */
    val defaultWaits: Boolean = false,
    /** Whether the server has yet to make it: it takes no events, but it can be changed. */
    val pending: Boolean = false,
    /** The key it had while it was [pending], so that what was opened then can find it. */
    val formerKey: CalendarKey? = null,
)

/** What the user may do with a calendar. A right the server does not name counts as missing. */
data class CalendarAccess(
    /** Create, change, and delete its events, and move events into or out of it. */
    val editEvents: Boolean = false,
    /** Answer the invitations in it. */
    val answer: Boolean = false,
    /** Delete the calendar itself. */
    val delete: Boolean = false,
) {
    companion object {
        /** The user's own calendar. */
        val Full = CalendarAccess(editEvents = true, answer = true, delete = true)
    }
}

/** One account's [calendars] in display order. */
data class CalendarAccount(
    val key: AccountKey,
    val name: String,
    /** The addresses the user takes part in events as, the default first. */
    val addresses: List<String> = emptyList(),
    val calendars: List<UserCalendar> = emptyList(),
    /** Whether the user may add a calendar to it. */
    val mayCreateCalendar: Boolean = false,
)
