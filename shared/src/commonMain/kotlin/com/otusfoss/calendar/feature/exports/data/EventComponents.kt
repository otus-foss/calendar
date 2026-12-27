package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.period
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonObject

/** An event with every date of it that was changed, each as a `VEVENT` with the same `UID`. */
internal fun CalendarText.event(
    event: CalendarEvent,
    context: ExportContext,
) {
    val series = event.seriesDates()
    // RFC 5545 wants one value type for a series and every date of it, so one time makes all of them times.
    val days =
        event.isWholeDays &&
            (series.excluded + series.added + series.changed.keys).all { it.time == MIDNIGHT } &&
            series.changed.values.all { it.isWholeDays }
    val clock = EventClock.of(event, days)
    val lone = event.recurrenceId?.toTimeOrNull()
    component(EVENT) {
        identity(event, event, context)
        if (lone != null) {
            val zone = event.json.text("recurrenceIdTimeZone")
            recurrenceId(lone, if (zone == null) clock else EventClock.ofZone(zone), context)
        }
        times(event, days, context)
        val start = event.json.text("start")?.toTimeOrNull()
        value("RRULE", (event.json["recurrenceRule"] as? JsonObject)?.ruleText(clock, start))
        with(clock) {
            times("EXDATE", series.excluded, context.zones)
            times("RDATE", series.added, context.zones)
        }
        details(event, context)
    }
    series.changed.forEach { (date, changed) ->
        component(EVENT) {
            identity(event, changed, context)
            recurrenceId(date, clock, context)
            times(changed, days, context)
            details(changed, context)
        }
    }
}

/** The `UID` of the [series] with the version of [event], which is the series itself or one date of it. */
private fun CalendarText.identity(
    series: CalendarEvent,
    event: CalendarEvent,
    context: ExportContext,
) {
    val created = event.json.moment("created")
    val updated = event.json.moment("updated")
    text("UID", series.uid ?: series.id)
    value("DTSTAMP", (updated ?: created ?: context.now).inUtc())
    value("CREATED", created?.inUtc())
    value("LAST-MODIFIED", updated?.inUtc())
    value("SEQUENCE", event.sequence.takeIf { it > 0 }?.toString())
}

/** Which date of a series this is, in the [clock] of the series. */
private fun CalendarText.recurrenceId(
    date: LocalDateTime,
    clock: EventClock,
    context: ExportContext,
) = with(clock) { times("RECURRENCE-ID", listOf(date), context.zones) }

private fun CalendarText.times(
    event: CalendarEvent,
    days: Boolean,
    context: ExportContext,
) {
    val start = event.json.text("start")?.toTimeOrNull()
    with(EventClock.of(event, days)) { times("DTSTART", listOfNotNull(start), context.zones) }
    val endZone = event.json.text("endTimeZone")?.takeIf { it != event.timeZone && !event.allDay }
    val end = endZone?.let(::timeZoneOrNull)?.let(event::period)?.end
    if (end == null) {
        value("DURATION", event.length?.text)
    } else {
        with(EventClock.ofZone(endZone)) { times("DTEND", listOf(end), context.zones) }
    }
    if (event.allDay && !days) value("SHOW-WITHOUT-TIME", "TRUE", Parameter("VALUE", "BOOLEAN"))
}

private fun CalendarText.details(
    event: CalendarEvent,
    context: ExportContext,
) {
    texts(event)
    places(event.json)
    links(event.json)
    people(event)
    alarms(event, context)
}

private const val EVENT = "VEVENT"
private val MIDNIGHT = LocalTime(0, 0)
