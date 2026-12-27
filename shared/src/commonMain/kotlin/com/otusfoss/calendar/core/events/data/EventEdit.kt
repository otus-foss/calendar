package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.data.EventChanges
import com.otusfoss.calendar.core.sync.data.SplitSource
import com.otusfoss.calendar.core.sync.data.asNewSeries
import com.otusfoss.calendar.core.sync.data.patched
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.edited
import com.otusfoss.core.jmap.calendars.eventPatch
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.patchedOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.patchedSeries
import com.otusfoss.core.jmap.calendars.recurrence.splitAt
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.uuid.Uuid

/**
 * One [change] to the occurrence [reading] shows, written for the scope the user picked. Edits of a
 * series go through Core's functions, which move its exceptions along.
 */
internal class EventEdit(
    private val change: DraftChange,
    private val reading: EventReading,
    private val scope: SeriesScope,
) {
    private val draft = change.draft
    private val stored = reading.stored
    private val occurrence = reading.occurrence

    /** Whether it changes one occurrence of a series and leaves the others. */
    private val alone = scope == SeriesScope.This && stored.isRecurring && occurrence.recurrenceId != null

    // The server keeps no reminder for one occurrence alone.
    val allowed: Boolean = change.allowed && !(alone && change.reminders)

    private val after = occurrence.event.changed()

    /** What differs of the occurrence, written for it. */
    private val patch = eventPatch(occurrence.event, after)

    val changesNothing: Boolean get() = patch.isEmpty() && !change.repeat && !change.calendar

    /** The key of the occurrence it changes. */
    val from: OccurrenceKey get() = reading.occurrence().key

    /** Writes it and returns where the occurrence is now; null when it could not be placed. */
    fun EventChanges.apply(): MovedOccurrence? {
        val id = occurrence.recurrenceId
        val leader = change.leader(stored)
        return when {
            !stored.isRecurring || id == null -> whole(JsonObject(patch + rule() + leader))
            alone -> whole(JsonObject(stored.patchedOccurrence(id, patch) + leader))
            scope == SeriesScope.All -> whole(asked(stored.patchedSeries(id, JsonObject(patch + rule() + leader))))
            else -> following(id)
        }
    }

    /** Changes the stored event by [patch], and moves it to the draft's calendar. */
    private fun EventChanges.whole(patch: JsonObject): MovedOccurrence? {
        val now = CalendarEvent(stored.json.patched(patch))
        val id = occurrence.recurrenceId?.takeUnless { alone }
        return placed(save(reissued(patch, now)), now, id?.let { now.dateAlong(it, stored, reading.zone) })
    }

    private fun EventChanges.following(id: LocalDateTime): MovedOccurrence? {
        val changes = JsonObject(patch + rule() + change.leader(stored))
        val split = stored.splitAt(id, changes, Uuid.random().toString())
        val rest = split.following ?: return whole(asked(split.patch))
        // The server sends a new event only to guests who have no answer yet.
        val asksAgain = change.notifySplit
        // The split gave it a uid of its own already.
        val own = JsonObject(change.reissued(rest) - "uid")
        val next = rest.asNewSeries(asksAgain, own)
        val at = recurrenceText(id)
        // The old series is cut last: if the new one is refused, nothing is lost. It stays in its calendar.
        val added = create(draft.calendar, next.json, asksAgain, SplitSource(reading.key, at, changes, own))
        patch(reading.key, split.patch, asksAgain, endsBefore = at)
        return placed(added, next)
    }

    // Built from the events, since a patch cannot name a participant and a property inside it.
    private fun reissued(
        patch: JsonObject,
        now: CalendarEvent,
    ): JsonObject {
        val own = change.reissued(now)
        if (own.isEmpty()) return patch
        return eventPatch(stored, CalendarEvent(stored.json.patched(patch).patched(JsonObject(own))))
    }

    private fun EventChanges.save(patch: JsonObject): EventKey {
        if (change.calendar) return move(reading.key, draft.calendar, patch, change.notify)
        patch(reading.key, patch, change.notify)
        return reading.key
    }

    private fun placed(
        event: EventKey,
        now: CalendarEvent,
        known: EventOccurrence? = null,
    ): MovedOccurrence? {
        val there = known ?: now.occurrenceAt(draft.time.start, occurrence.recurrenceId, reading.zone) ?: return null
        return MovedOccurrence(there.keyIn(event), now.json.localStart())
    }

    private fun CalendarEvent.changed(): CalendarEvent {
        val organizer = change.target.organizer()
        val next =
            edited {
                if (change.title) title(draft.title)
                if (change.time) time(draft.time.start, draft.time.end, reading.zone, draft.time.allDay)
                if (change.place) place(draft.place)
                if (change.people && organizer != null) {
                    people(organizer, (change.ownGuests + draft.people).invitees())
                }
                if (change.time || change.account) askAgain()
            }
        return if (alone) next else next.reminding(draft.reminders)
    }

    // What the form shows is what rings, also when a new time or calendar would bring other defaults.
    private fun CalendarEvent.reminding(wanted: List<Duration>): CalendarEvent {
        val there = if (change.calendar) edited { calendar(change.target.shownAs.key.id) } else this
        val own = reading.calendars.holding(reading.key, stored)
        val defaults = if (change.calendar) listOf(change.target) else own
        return if (there.reminderTimes(defaults).toSet() == wanted.toSet()) this else edited { reminders(wanted) }
    }

    /** The series with everyone asked again, when [patch] calls for it, their single answers included. */
    private fun asked(patch: JsonObject): JsonObject {
        if (!change.asksAgain) return patch
        return eventPatch(stored, CalendarEvent(stored.json.patched(patch)).edited { askAgain() })
    }

    /** The new rule as a change of the event, weekdays as its own zone counts them. */
    private fun rule(): Map<String, JsonElement> {
        if (!change.repeat) return emptyMap()
        val rule = draft.repeat.rule(draft.time.start.dayOfWeek, after.dayShift(reading.zone))
        return mapOf("recurrenceRule" to (rule ?: JsonNull))
    }
}

/**
 * The date that [id] of the series as it [was] is now. A change of every date can move the series, and a
 * date keeps its place in it, not a day it had been moved to by hand.
 */
private fun CalendarEvent.dateAlong(
    id: LocalDateTime,
    was: CalendarEvent,
    zone: TimeZone,
): EventOccurrence? {
    val from = was.json.localStart()
    val to = json.localStart()
    return if (from == null || to == null) null else occurrence(recurrenceText(id.movedAlong(from, to)), zone)
}
