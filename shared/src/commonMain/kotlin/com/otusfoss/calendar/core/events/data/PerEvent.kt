package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What [make] says of every event, made again only for those that changed. */
internal class PerEvent<T>(
    private val make: (CalendarEvent) -> T,
) {
    private val lock = Mutex()
    private var source: Map<EventKey, CalendarEvent>? = null
    private var made: Map<EventKey, Made<T>> = emptyMap()

    suspend fun of(events: Map<EventKey, CalendarEvent>): Map<EventKey, Made<T>> =
        lock.withLock {
            if (events !== source) {
                made = events.mapValues { (key, event) -> made[key]?.takeIf { it.event === event } ?: entry(event) }
                source = events
            }
            made
        }

    private fun entry(event: CalendarEvent) = Made(event, make(event))

    internal class Made<T>(
        val event: CalendarEvent,
        val value: T,
    )
}
