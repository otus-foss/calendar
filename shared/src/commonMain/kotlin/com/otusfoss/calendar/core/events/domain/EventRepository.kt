package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDateRange

/**
 * The events of every login, read from the device's copy, so they are there offline. Each flow
 * emits again when an event, a calendar, or the device's time zone changes. A change shows in them
 * at once, before its result is known; a refused one is taken back.
 */
interface EventRepository {
    /**
     * Every occurrence that touches [days] in a calendar that is shown, in [OccurrenceOrder].
     * Called-off events and series the user declined are left out. Those that await an answer are not, nor
     * is anything else the user declined, so that they can change their mind.
     */
    fun occurrences(days: LocalDateRange): Flow<List<Occurrence>>

    /** The same [occurrences], each with its reminders. */
    fun remindedOccurrences(days: LocalDateRange): Flow<List<RemindedOccurrence>>

    /** One occurrence; null when it is gone. An open page keeps its key, which follows what edits make of it. */
    fun event(key: OccurrenceKey): Flow<EventDetails?>

    /**
     * Says that [key] was picked from what is listed now. A series that moves by a week gives each
     * date the key of the next, and [event] would follow the date that had it before.
     */
    fun picked(key: OccurrenceKey)

    /**
     * What else [clashes][EventTime.clashesWith] with [time], besides the event [except] and its copies
     * in other accounts: what keeps the user busy, and invitations that await their answer.
     */
    fun clashes(
        time: EventTime,
        except: EventKey? = null,
    ): Flow<List<Occurrence>>

    /**
     * Creates or changes an event. [scope] says which occurrences of a series change; it means
     * nothing for a single event. With people on the event, the server tells them.
     */
    suspend fun save(
        draft: EventDraft,
        scope: SeriesScope = SeriesScope.All,
    ): ChangeResult

    /** Deletes an event, or part of a series. It is gone from every flow, and can come back until it is sent. */
    suspend fun delete(
        key: OccurrenceKey,
        scope: SeriesScope = SeriesScope.All,
    ): HeldChange
}
