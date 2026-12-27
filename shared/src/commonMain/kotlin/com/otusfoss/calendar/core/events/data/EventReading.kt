package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.MIDNIGHT
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.ReminderTiming
import com.otusfoss.calendar.core.events.domain.after
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.EventAlert
import com.otusfoss.core.jmap.calendars.effectiveAlerts
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration

/**
 * One [occurrence] of the [stored] event of [key], read against the calendar it shows in. It is the
 * one place that turns server objects into what screens show.
 */
internal class EventReading(
    val key: EventKey,
    val stored: CalendarEvent,
    val occurrence: EventOccurrence,
    val calendar: EventCalendar,
    val calendars: EventCalendars,
    val zone: TimeZone,
) {
    private val event = occurrence.event
    val participation = Participation(event, calendar.addresses)

    /** Whether its organizer cancelled it. A server keeps it with the guests, and only marks it. */
    val calledOff: Boolean get() = event.isCancelled

    /** Whether the user declined all of the series it belongs to, and this time with it. */
    private val declinedWithSeries: Boolean by lazy {
        participation.declined && stored.isRecurring && Participation(stored, calendar.addresses).declined
    }

    /** Whether it still shows, though the user declined it. */
    val declined: Boolean get() = participation.declined && !declinedWithSeries

    /** Whether no view shows it: called off, a draft, or declined with its whole series. */
    val hidden: Boolean get() = calledOff || event.isDraft || declinedWithSeries

    val inShownCalendar: Boolean get() = calendar.shownAs.shown

    fun occurrence(): Occurrence {
        val rights = calendar.shownAs.access
        val awaits = participation.unanswered && rights.answer
        // What another organizes belongs to them, though a server would take the change.
        val own = event.isOrigin && (participation.organizes || !participation.hasPeople)
        val counted = calendars.counts(event, calendars.holding(key, event).ifEmpty { listOf(calendar) })
        return Occurrence(
            key = occurrence.keyIn(key),
            calendar = calendar.shownAs.key,
            title = event.title,
            time = occurrence.time(zone),
            place = event.place,
            color = calendar.shownAs.color,
            repeats = stored.isRecurring,
            busy = counted && !awaits && !declined && event.freeBusyStatus != "free",
            counted = counted,
            awaitsAnswer = awaits,
            declined = declined,
            access = EventAccess(edit = rights.editEvents && own, answer = participation.invited && rights.answer),
            uid = event.uid,
        )
    }

    // The rule names its weekdays as this date shows them, and [EventEdit] writes them back by the same days.
    fun details(): EventDetails =
        EventDetails(
            occurrence = occurrence(),
            repeat = stored.repeat(event.dayShift(zone), zone),
            reminders = reminders(),
            timing = reminderTiming(),
            people = participation.people(),
            hasGuests = stored.hasGuests(),
            rule = stored.ruleFrom(occurrence),
        )

    fun reminders(): List<Duration> = event.reminderTimes(calendars.holding(key, event))

    fun reminderTiming(): ReminderTiming {
        val alerts = event.reminderAlerts(calendars.holding(key, event))
        return ReminderTiming(
            inHours =
                alerts
                    .groupBy { it.before }
                    .filterValues { same -> same.none { it.inDays } }
                    .keys
                    .filterNotNullTo(HashSet()),
            // The latest dismissal of a lead counts, so it comes last.
            dismissed =
                alerts
                    .sortedBy { it.acknowledged }
                    .mapNotNull { alert -> alert.acknowledged?.let { checkNotNull(alert.before) to it } }
                    .toMap(),
        )
    }
}

/** How long before the start it reminds: its own, or the defaults of its [calendars] while it uses those. */
internal fun CalendarEvent.reminderTimes(calendars: List<EventCalendar>): List<Duration> =
    reminderAlerts(calendars)
        .mapNotNull { it.before }
        .distinct()
        .sorted()

private fun CalendarEvent.reminderAlerts(calendars: List<EventCalendar>): List<EventAlert> =
    effectiveAlerts(calendars.mapNotNull { it.stored }).filter { it.isReminder }

/**
 * The rule as it is written, to make a deleted series again from [occurrence]; null where it would mean
 * something else there: a date that reads differently than the rule names it, or a count already begun.
 */
private fun CalendarEvent.ruleFrom(occurrence: EventOccurrence): String? {
    val written = json["recurrenceRule"] as? JsonObject ?: return null
    val counted = "count" in written && occurrence.recurrenceId != json.localStart()
    return written.toString().takeIf { occurrence.start == occurrence.recurrenceId && !counted }
}

/** The key of this occurrence of the event [event]. */
internal fun EventOccurrence.keyIn(event: EventKey) = OccurrenceKey(event, recurrenceId?.let(::recurrenceText))

/** A recurrence id as keys and overrides write it, seconds included. */
internal fun recurrenceText(id: LocalDateTime): String = LocalDateTime.Formats.ISO.format(id)

/** Its times on the clock in [zone]. Whole days end at a midnight, and nothing ends before it starts. */
private fun EventOccurrence.time(zone: TimeZone): EventTime =
    when {
        event.allDay -> wholeDays()
        end > start -> EventTime(start, end).withinItsDays(end, zone)
        else -> countedFromStart().withinItsDays(end, zone)
    }

// A clock that jumps over midnight, or goes back before it, can read an end on a day that the event,
// which ends at [end] in [zone], has no part of.
private fun EventTime.withinItsDays(
    end: LocalDateTime,
    zone: TimeZone,
): EventTime {
    if (lastDay == start.date) return this
    val reached = end.toInstant(zone) > end.date.atStartOfDayIn(zone)
    val last = if (reached) end.date else end.date.minus(1, DateTimeUnit.DAY)
    return if (lastDay > last) copy(end = last.plus(1, DateTimeUnit.DAY).atTime(MIDNIGHT)) else this
}

private fun EventOccurrence.wholeDays(): EventTime {
    val after = if (end.time == MIDNIGHT) end.date else end.date.plus(1, DateTimeUnit.DAY)
    return EventTime.wholeDays(start.date, maxOf(start.date, after.minus(1, DateTimeUnit.DAY)))
}

// Clocks that go back make an end read as at or before the start, so its length counts from there.
private fun EventOccurrence.countedFromStart(): EventTime {
    val length = event.period(TimeZone.UTC)?.let { it.end.toInstant(TimeZone.UTC) - it.start.toInstant(TimeZone.UTC) }
    return EventTime(start, start.after(length ?: Duration.ZERO))
}
