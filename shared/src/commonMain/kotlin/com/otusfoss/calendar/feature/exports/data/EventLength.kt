package com.otusfoss.calendar.feature.exports.data

/** A length of time in whole [days] and, after those, hours, minutes, and seconds. */
internal class EventLength private constructor(
    private val days: Int,
    private val hours: Int,
    private val minutes: Int,
    private val seconds: Int,
) {
    val wholeDays: Boolean get() = hours == 0 && minutes == 0 && seconds == 0

    /**
     * As RFC 5545, section 3.3.6, writes it, which is stricter than JSCalendar: no weeks beside days,
     * no fractions, and no gap between hours and seconds. Empty for no time.
     */
    val text: String
        get() {
            val time =
                listOfNotNull(
                    "${hours}H".takeIf { hours > 0 },
                    "${minutes}M".takeIf { minutes > 0 || (hours > 0 && seconds > 0) },
                    "${seconds}S".takeIf { seconds > 0 },
                ).joinToString("")
            val parts =
                listOf("${days}D".takeIf { days > 0 }.orEmpty(), "T$time".takeIf { time.isNotEmpty() }.orEmpty())
            return parts.joinToString("").ifNotEmpty { "P$it" }
        }

    companion object {
        /** Null when [duration] is no JSCalendar Duration. */
        fun parse(duration: String): EventLength? {
            val parts = DURATION.matchEntire(duration)?.groupValues?.drop(1)
            val numbers = parts?.mapNotNull { it.ifEmpty { "0" }.toIntOrNull() }
            if (numbers == null || numbers.size < parts.size) return null
            val (weeks, days) = numbers
            val (hours, minutes, seconds) = numbers.drop(2)
            return EventLength(weeks * DAYS_IN_WEEK + days, hours, minutes, seconds)
        }
    }
}

private inline fun String.ifNotEmpty(change: (String) -> String): String = if (isEmpty()) this else change(this)

private val DURATION = Regex("""P(?!$)(?:(\d+)W)?(?:(\d+)D)?(?:T(?=\d)(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)(?:\.\d+)?S)?)?""")
private const val DAYS_IN_WEEK = 7
