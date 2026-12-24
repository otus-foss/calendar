package com.otusfoss.calendar.feature.exports.data

import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.offsetAt
import kotlin.math.absoluteValue

/** The time zones a file refers to, each with the first year it is used for. */
internal class UsedZones {
    private val years = mutableMapOf<String, Int>()

    fun use(
        id: String,
        year: Int,
    ) {
        years[id] = minOf(year, years[id] ?: year)
    }

    /** Writes each as a `VTIMEZONE`. One this device does not know stays a name alone. */
    fun writeTo(text: CalendarText) =
        years.entries.sortedBy { it.key }.forEach { (id, year) ->
            timeZoneOrNull(id)?.let { text.timeZone(id, it, year.coerceIn(FIRST_YEAR, END - 1)) }
        }
}

/**
 * The offsets of [zone] since the year [first] (RFC 5545, section 3.6.5): what follows a yearly rule
 * as that rule, other changes by their dates.
 */
private fun CalendarText.timeZone(
    id: String,
    zone: TimeZone,
    first: Int,
) = component("VTIMEZONE") {
    text("TZID", id)
    // The year before has the changes that lead to the offset the first year starts with.
    val changes = zone.changes(first - 1, END)
    if (changes.firstOrNull()?.let { it.at < startOf(first) } != true) steady(zone, first - 1)
    val (yearly, single) = changes.byRule()
    yearly.forEach { observance(it.changes.first()) { value("RRULE", it.rule(END)) } }
    single.groupBy { it.from to it.to }.values.forEach { same ->
        observance(same.first()) { value("RDATE", same.drop(1).joinToString(",") { it.local.basic() }) }
    }
}

/** The offset [zone] has from the start of [year] until its first change. */
private fun CalendarText.steady(
    zone: TimeZone,
    year: Int,
) {
    val start = startOf(year)
    val offset = zone.offsetAt(start)
    observance(ZoneChange(start, offset, offset)) {}
}

private fun CalendarText.observance(
    first: ZoneChange,
    repeats: CalendarText.() -> Unit,
) = component(if (first.to.totalSeconds > first.from.totalSeconds) "DAYLIGHT" else "STANDARD") {
    value("DTSTART", first.local.basic())
    value("TZOFFSETFROM", first.from.basic())
    value("TZOFFSETTO", first.to.basic())
    repeats()
}

/** Such as `+0530`, with seconds only where it has some. */
private fun UtcOffset.basic(): String {
    val total = totalSeconds.absoluteValue
    val parts = listOf(total / HOUR, total % HOUR / MINUTE, total % MINUTE)
    val told = if (parts.last() == 0) parts.dropLast(1) else parts
    val sign = if (totalSeconds < 0) "-" else "+"
    return told.joinToString("", sign) { it.toString().padStart(2, '0') }
}

/** Before it, clocks kept the time of their own town. */
private const val FIRST_YEAR = 1900

/** No event is planned this far ahead, and a rule that lasts until then has no end. */
private const val END = 2100
private const val HOUR = 3600
private const val MINUTE = 60
