package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.events.domain.Occurrence

/**
 * The calendar an answer to [event] starts with: the event's own when the user may write to it, else
 * its account's default, else the account's first writable one. An answer never leaves the account.
 */
fun answerCalendar(
    event: Occurrence,
    accounts: List<CalendarAccount>,
): CalendarKey {
    val own = accounts.find(event.calendar)?.access
    if (own != null && (own.editEvents || own.answer)) return event.calendar
    val writable = accounts.writableCalendars(event.calendar)
    return (writable.firstOrNull { it.accountDefault } ?: writable.firstOrNull())?.key ?: event.calendar
}

/** The account to pick another calendar from, or null when [current] is the only choice. */
fun calendarChoices(
    current: CalendarKey,
    accounts: List<CalendarAccount>,
): CalendarAccount? {
    val writable = accounts.writableCalendars(current)
    if (writable.size < 2 || writable.none { it.key == current }) return null
    return accounts.firstOrNull { it.key == current.account }
}

private fun List<CalendarAccount>.writableCalendars(of: CalendarKey): List<UserCalendar> =
    firstOrNull { it.key == of.account }
        ?.calendars
        .orEmpty()
        .filter { it.access.editEvents }
