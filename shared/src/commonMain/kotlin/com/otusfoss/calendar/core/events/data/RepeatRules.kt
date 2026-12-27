package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.Frequency
import com.otusfoss.core.jmap.calendars.recurrence.NDay
import com.otusfoss.core.jmap.calendars.recurrence.RecurrenceRule
import com.otusfoss.core.jmap.calendars.recurrence.recurrence
import com.otusfoss.core.jmap.calendars.recurrence.toJson
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * How this stored event repeats, as the form names it, with its weekdays [shift] days later and its
 * end as a day in [zone].
 */
internal fun CalendarEvent.repeat(
    shift: Int,
    zone: TimeZone,
): Repeat {
    val written = json["recurrenceRule"] as? JsonObject ?: return Repeat.Never
    val rule = recurrence
    val start = json.localStart()
    return when {
        rule == null || start == null -> {
            unread(written)
        }

        else -> {
            val endless = rule.copy(count = null, until = null)
            // What the form would make of it, its end aside; a weekly rule with an end keeps those days.
            val made = endless.takeIf { it.isPlain(start) }?.plain(start.dayOfWeek.shifted(shift), shift)
            val ends = rule.until?.let { lastDay(it, start.time, zone) }
            if (made != null && rule == endless) made else rule.custom((made as? Repeat.Weekly)?.days.orEmpty(), ends)
        }
    }
}

// The day of the last date a rule ending at [until] can give, in [zone]. A clock change can put it
// another number of days away from its own zone than the start.
private fun CalendarEvent.lastDay(
    until: LocalDateTime,
    time: LocalTime,
    zone: TimeZone,
): LocalDate {
    val last = if (until.time < time) until.date.minus(1, DateTimeUnit.DAY) else until.date
    val start = JsonPrimitive(recurrenceText(last.atTime(time)))
    val shift = CalendarEvent(JsonObject(json + ("start" to start))).dayShift(zone)
    return if (shift == 0) until.date else last.plus(shift, DateTimeUnit.DAY)
}

/** How many days later a clock in [zone] shows this event's start than its own zone's clock does. */
internal fun CalendarEvent.dayShift(zone: TimeZone): Int {
    val own = json.localStart() ?: return 0
    return period(zone)?.let { own.date.daysUntil(it.start.date) } ?: 0
}

/**
 * The JSCalendar rule for this, null for no repeating. [startDay] is the start's weekday as the form
 * has it, and weekdays go back by [shift] days into the event's zone. A [Repeat.Custom] rule is
 * never written, so it has none.
 */
internal fun Repeat.rule(
    startDay: DayOfWeek,
    shift: Int = 0,
): JsonObject? =
    when (this) {
        Repeat.Never -> null
        is Repeat.Custom -> null
        Repeat.Daily -> RecurrenceRule(Frequency.Daily).toJson()
        is Repeat.Weekly -> weekly(days - startDay, days.map { it.shifted(-shift) }).toJson()
        Repeat.Monthly -> RecurrenceRule(Frequency.Monthly).toJson()
        Repeat.Yearly -> RecurrenceRule(Frequency.Yearly).toJson()
    }

// A rule of the start's day alone names no days, so it follows the start when that moves.
private fun weekly(
    others: Set<DayOfWeek>,
    days: List<DayOfWeek>,
): RecurrenceRule =
    RecurrenceRule(Frequency.Weekly, byDay = if (others.isEmpty()) emptyList() else days.sorted().map { NDay(it) })

private fun RecurrenceRule.plain(
    startDay: DayOfWeek,
    shift: Int,
): Repeat =
    when (frequency) {
        Frequency.Daily -> Repeat.Daily
        Frequency.Weekly -> Repeat.Weekly(byDay.map { it.day.shifted(shift) }.toSet().ifEmpty { setOf(startDay) })
        Frequency.Monthly -> Repeat.Monthly
        Frequency.Yearly -> Repeat.Yearly
        else -> custom()
    }

private fun RecurrenceRule.custom(
    days: Set<DayOfWeek> = emptySet(),
    ends: LocalDate? = until?.date,
): Repeat = Repeat.Custom(interval, frequency.unit(), ends, count, days)

// A rule with parts Core does not read is still named by how often it comes.
private fun unread(rule: JsonObject): Repeat {
    val written = (rule["frequency"] as? JsonPrimitive)?.contentOrNull
    val frequency = Frequency.entries.firstOrNull { it.name.equals(written, ignoreCase = true) }
    return Repeat.Custom((rule["interval"] as? JsonPrimitive)?.intOrNull ?: 1, (frequency ?: Frequency.Daily).unit())
}

private fun Frequency.unit(): RepeatUnit =
    when (this) {
        Frequency.Yearly -> RepeatUnit.Year
        Frequency.Monthly -> RepeatUnit.Month
        Frequency.Weekly -> RepeatUnit.Week
        Frequency.Daily -> RepeatUnit.Day
        Frequency.Hourly -> RepeatUnit.Hour
        Frequency.Minutely -> RepeatUnit.Minute
        Frequency.Secondly -> RepeatUnit.Second
    }

private fun DayOfWeek.shifted(days: Int): DayOfWeek = DayOfWeek.entries[(ordinal + days).mod(DayOfWeek.entries.size)]
