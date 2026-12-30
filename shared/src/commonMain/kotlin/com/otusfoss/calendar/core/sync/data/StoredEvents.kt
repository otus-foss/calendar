package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject

/**
 * Every event of every login, as the raw `CalendarEvent` JSON of its server with the waiting
 * changes laid over it, and the way to change them. All of it is in memory after the first read.
 */
class StoredEvents internal constructor(
    private val copy: DeviceCopy,
    private val queue: ChangeQueue,
) {
    /** Null until the device's copy has been read. */
    val events: StateFlow<Map<EventKey, CalendarEvent>?> = copy.events

    /**
     * The invitations that are only in a mail, each in the calendar its answer goes to unless the user
     * picks another. They are not among [events], since they are on no day before they are answered.
     */
    val invitations: StateFlow<Map<EventKey, CalendarEvent>> = copy.invitations

    /** The `Calendar` objects the events are in, with waiting changes. Null until read. */
    val calendars: StateFlow<Map<CalendarKey, JsonObject>?> = copy.calendars

    /** One event as it changes; null while it is not there. */
    fun event(key: EventKey): Flow<CalendarEvent?> = events.map { it?.get(key) }.distinctUntilChanged()

    /** Saves the changes [build] makes, which show at once, and sends them. A refusal gives [form] back. */
    suspend fun save(
        form: List<String> = emptyList(),
        build: EventChanges.() -> Unit,
    ): ChangeResult = queue.save(changes(held = false, form, build))

    /** Like [save], but the changes stay on the device until [HeldChange.send] or the next start. */
    suspend fun hold(build: EventChanges.() -> Unit): HeldChange = queue.hold(changes(held = true, build = build))

    private fun changes(
        held: Boolean,
        form: List<String> = emptyList(),
        build: EventChanges.() -> Unit,
    ): (CopyState) -> List<WaitingChange> = { EventChanges(it, held).apply(build).queued(form) }
}
