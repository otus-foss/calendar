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
    /** The server's object, which holds the default alerts. */
    val stored: Calendar? = null,
)

/** Every account's calendars, as events are read against them. */
internal data class EventCalendars(
    private val calendars: Map<CalendarKey, EventCalendar>,
) {
    operator fun get(key: CalendarKey): EventCalendar? = calendars[key]

    /** Every address the user has, lowercase. */
    fun addresses(): Set<String> =
        calendars.values
            .flatMap { it.addresses }
            .map { it.bareAddress().lowercase() }
            .toSet()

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
                val name = accounts[account.key]?.userName.orEmpty()
                account.calendars.map { EventCalendar(it, account.addresses, name, stored[it.key]?.calendar()) }
            }.associateBy { it.shownAs.key },
    )
}
