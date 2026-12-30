package com.otusfoss.calendar.feature.exports.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UsedZonesTest {
    private fun zone(
        id: String,
        year: Int,
    ): String =
        CalendarText()
            .also { text -> UsedZones().apply { use(id, year) }.writeTo(text) }
            .toString()
            .replace("\r\n", "\n")

    @Test
    fun aZoneWithoutClockChangesKeepsItsOffset() {
        val expected =
            """
            BEGIN:VTIMEZONE
            TZID:Asia/Kolkata
            BEGIN:STANDARD
            DTSTART:20250101T053000
            TZOFFSETFROM:+0530
            TZOFFSETTO:+0530
            END:STANDARD
            END:VTIMEZONE

            """.trimIndent()
        assertEquals(expected, zone("Asia/Kolkata", 2026))
    }

    @Test
    fun aRuleThatChangedEndsBeforeTheNext() {
        val newYork = zone("America/New_York", 2005)

        assertTrue("RRULE:FREQ=YEARLY;BYMONTH=4;BYDAY=1SU;UNTIL=20060402T070000Z" in newYork, newYork)
        assertTrue("RRULE:FREQ=YEARLY;BYMONTH=3;BYDAY=2SU\n" in newYork, newYork)
    }

    @Test
    fun aSundayAfterADayOfTheMonthIsFoundByThatWeek() {
        assertTrue("RRULE:FREQ=YEARLY;BYMONTH=9;BYDAY=SU;BYMONTHDAY=2,3,4,5,6,7,8\n" in zone("America/Santiago", 2026))
    }

    @Test
    fun changesWithoutARuleAreWrittenByDate() {
        // Istanbul stopped changing its clocks in 2016, after two years with days of their own.
        val istanbul = zone("Europe/Istanbul", 2015)

        assertTrue("RDATE:20151108T040000" in istanbul, istanbul)
        assertTrue("RRULE" !in istanbul, istanbul)
    }
}
