package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.calendars.data.sameCalendars
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What events are read from, taken at one moment. */
internal class EventSnapshot(
    val events: Map<EventKey, CalendarEvent>,
    /** The invitations that are only in a mail. No list or day has them, only their own page. */
    val invitations: Map<EventKey, CalendarEvent>,
    val calendars: EventCalendars,
    val zone: TimeZone,
) {
    /** One [occurrence] of the [stored] event as screens show it; null when its calendar is gone. */
    fun reading(
        key: EventKey,
        stored: CalendarEvent,
        occurrence: EventOccurrence,
        calendar: EventCalendar? = calendars.of(key, stored),
    ): EventReading? = calendar?.let { EventReading(key, stored, occurrence, it, calendars, zone) }

    /** The event or mailed invitation of [key]. */
    fun stored(key: EventKey): CalendarEvent? = events[key] ?: invitations[key]

    fun reading(key: OccurrenceKey): EventReading? =
        stored(key.event)?.let { stored ->
            stored.occurrence(key.recurrenceId, zone)?.let { reading(key.event, stored, it) }
        }

    /** What the page of [key] shows; null when it is gone or was called off. */
    fun details(key: OccurrenceKey): EventDetails? =
        reading(key)?.takeUnless { it.calledOff }?.let { it.details().copy(otherDate = it.stored.endedWithout(key)) }
}

/**
 * The events as they change, with their calendars and the zone. Nothing comes before the device's
 * copy has been read.
 */
internal fun DeviceCalendars.snapshots(zones: Flow<TimeZone>): Flow<EventSnapshot> =
    combine(
        events.events.filterNotNull(),
        events.invitations,
        copy.state
            .filter { it.read }
            .distinctUntilChanged(::sameCalendars)
            .map { it.eventCalendars() },
        zones,
        ::EventSnapshot,
    )

/** The device's zone now and after each change of it, which is looked up since nothing shared tells of one. */
internal fun DeviceClock.zones(): Flow<TimeZone> =
    flow {
        while (true) {
            emit(zone())
            delay(ZONE_CHECK)
        }
    }.distinctUntilChanged()

private val ZONE_CHECK = 5.seconds

/** Now and every minute, for what changes by the clock alone. */
internal fun everyMinute(): Flow<Unit> =
    flow {
        while (true) {
            emit(Unit)
            delay(1.minutes)
        }
    }
