package com.otusfoss.calendar.core.calendars.domain

/** Every account's calendars in display order. */
val List<CalendarAccount>.calendars: List<UserCalendar>
    get() = flatMap { it.calendars }

/** Without the accounts that have no calendar yet, which only New calendar and an import can use. */
val List<CalendarAccount>.withCalendars: List<CalendarAccount>
    get() = filter { it.calendars.isNotEmpty() }

/** The calendar with [key]; null once it was removed. */
fun List<CalendarAccount>.find(key: CalendarKey?): UserCalendar? = calendars.firstOrNull { it.key == key }

/** As [find], and also the calendar that had [key] before the server gave it its own. */
fun List<CalendarAccount>.follow(key: CalendarKey): UserCalendar? =
    find(key) ?: calendars.firstOrNull { it.formerKey == key }

/**
 * Where a new event goes: the user's [choice] while it can still be written to, else the first
 * account's default calendar, else the first calendar that takes events. Null when none does.
 */
fun List<CalendarAccount>.defaultCalendar(choice: CalendarKey?): UserCalendar? {
    val writable = calendars.filter { it.access.editEvents }
    return writable.firstOrNull { it.key == choice }
        ?: writable.firstOrNull { it.accountDefault }
        ?: writable.firstOrNull()
}

/** The calendars of the account that take new events now. */
val CalendarAccount.writable: List<UserCalendar>
    get() = calendars.filter { it.access.editEvents && !it.pending }

/**
 * What a choice among these starts with when the sidebar shows [picked]; null for the first. An account
 * that [all] lacks stays, since it may only be unread, and the user then chooses again.
 */
fun List<CalendarAccount>.startingWith(
    picked: AccountKey?,
    all: List<CalendarAccount>,
): AccountKey? = picked.takeIf { key -> any { it.key == key } || all.none { it.key == key } }

/** Whether events from a file can go into the account. */
val CalendarAccount.takesImports: Boolean
    get() = mayCreateCalendar || writable.isNotEmpty()
