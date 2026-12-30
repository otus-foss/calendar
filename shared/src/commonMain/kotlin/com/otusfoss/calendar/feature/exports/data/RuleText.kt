package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * A JSCalendar `RecurrenceRule` as an `RRULE` (RFC 5545, section 3.3.10, and RFC 7529). It writes
 * every part, also those the app does not show. Null without a frequency.
 */
internal fun JsonObject.ruleText(clock: EventClock): String? {
    val frequency = text("frequency")?.keyword() ?: return null
    val skip = text("skip")?.keyword()?.takeUnless { it == "OMIT" }
    // A skip needs the calendar system named beside it.
    val system = text("rscale")?.keyword() ?: skip?.let { "GREGORIAN" }
    return listOf(
        "RSCALE" to system,
        "FREQ" to frequency,
        "INTERVAL" to number("interval")?.takeIf { it > 1 }?.toString(),
        "COUNT" to number("count")?.toString(),
        "UNTIL" to text("until")?.toTimeOrNull()?.let(clock::until),
        "BYSECOND" to numbers("bySecond"),
        "BYMINUTE" to numbers("byMinute"),
        "BYHOUR" to numbers("byHour"),
        "BYDAY" to weekdays(),
        "BYMONTHDAY" to numbers("byMonthDay"),
        "BYYEARDAY" to numbers("byYearDay"),
        "BYWEEKNO" to numbers("byWeekNo"),
        "BYMONTH" to values("byMonth").filter(MONTH::matches).joinToString(","),
        "BYSETPOS" to numbers("bySetPosition"),
        "WKST" to text("firstDayOfWeek")?.keyword()?.takeUnless { it == "MO" },
        "SKIP" to skip,
    ).filterNot { (_, value) -> value.isNullOrEmpty() }.joinToString(";") { (name, value) -> "$name=$value" }
}

private fun JsonObject.numbers(name: String): String = values(name).mapNotNull(String::toIntOrNull).joinToString(",")

/** Such as `MO,-1FR`. */
private fun JsonObject.weekdays(): String =
    (this["byDay"] as? JsonArray)
        .orEmpty()
        .filterIsInstance<JsonObject>()
        .mapNotNull { day -> day.text("day")?.keyword()?.let { "${day.number("nthOfPeriod") ?: ""}$it" } }
        .joinToString(",")

/** A month's number, with an `L` for a leap month of another calendar system. */
private val MONTH = Regex("""\d{1,2}L?""")
