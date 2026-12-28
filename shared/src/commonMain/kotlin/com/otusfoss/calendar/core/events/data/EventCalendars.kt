package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.calendars.data.calendar
import com.otusfoss.calendar.core.calendars.data.calendarAccounts
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.data.CopyState
import com.otusfoss.calendar.core.sync.data.shownCalendars
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.bareAddress

/** A calendar as its events are read against it. */
internal data class EventCalendar(
    val shownAs: UserCalendar,
    /** The addresses the user takes part as in its account, the default first. */
    val addresses: List<String>,
    /** The name that goes with the default address. */
    val userName: String,
    /** Whether its account is the user's own rather than one shared with them. */
    val own: Boolean,
    /** The server's object, which holds the default alerts. */
    val stored: Calendar? = null,
) {
    /**
     * Which of its events are the user's own time: `all`, `attending`, or `none`. Unless the server says
     * otherwise, the user's own calendars count and those shared with them do not.
     */
    val availability: String get() = stored?.includeInAvailability ?: if (own) "all" else "none"
}

/** Every account's calendars, as events are read against them. */
internal data class EventCalendars(
    private val calendars: Map<CalendarKey, EventCalendar>,
) {
    operator fun get(key: CalendarKey): EventCalendar? = calendars[key]

    /**
     * The addresses of the user's own accounts, lowercase. A shared account can name its owner's, who is
     * someone else.
     */
    fun ownAddresses(): Set<String> =
        calendars.values
            .filter { it.own }
            .flatMap { it.addresses }
            .map { it.bareAddress().lowercase() }
            .toSet()

    /** Whether [event] is the user's own time, which it is when one of the [holding] calendars says so. */
    fun counts(
        event: CalendarEvent,
        holding: List<EventCalendar>,
    ): Boolean {
        val attends by lazy { Participation(event, ownAddresses().toList()).attends }
        return holding.any { it.availability == "all" || (it.availability == "attending" && attends) }
    }

    /** Those of its calendars [event] is in that the device has. */
    fun holding(
        key: EventKey,
        event: CalendarEvent,
    ): List<EventCalendar> = event.calendarIds.mapNotNull { calendars[CalendarKey(key.account, it)] }

    /** The calendar [event] shows in: a shown one of its own, else its first. Null when the device has none. */
    fun of(
        key: EventKey,
        event: CalendarEvent,
    ): EventCalendar? {
        val own = holding(key, event)
        return own.firstOrNull { it.shownAs.shown } ?: own.firstOrNull()
    }
}

/** The calendars as they show now, waiting changes included. */
internal fun CopyState.eventCalendars(): EventCalendars {
    val stored = shownCalendars()
    return EventCalendars(
        calendarAccounts()
            .flatMap { account ->
                val kept = accounts[account.key]
                val name = kept?.userName.orEmpty()
                val own = kept?.own != false
                account.calendars.map { EventCalendar(it, account.addresses, name, own, stored[it.key]?.calendar()) }
            }.associateBy { it.shownAs.key },
    )
}
