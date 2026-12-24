package com.otusfoss.calendar.core.events.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EventTimeTest {
    private val day = LocalDate(2026, 10, 14)
    private val next = LocalDate(2026, 10, 15)

    @Test
    fun anEventEndingAtMidnightStaysOnItsDay() {
        val evening = EventTime(at(14, 22), at(15, 0))
        assertEquals(day..day, evening.days)
    }

    @Test
    fun anEventPastMidnightTouchesBothDays() {
        assertEquals(day..next, EventTime(at(14, 22), at(15, 1)).days)
    }

    @Test
    fun anEventWithoutLengthAtMidnightIsOnThatDay() {
        assertEquals(day..day, EventTime(at(14, 0), at(14, 0)).days)
    }

    @Test
    fun wholeDaysEndAtTheMidnightAfterTheLast() {
        val time = EventTime.wholeDays(day, next)
        assertEquals(LocalDateTime(2026, 10, 16, 0, 0), time.end)
        assertEquals(day..next, time.days)
    }

    @Test
    fun wholeDaysJoinTheirDays() {
        assertTrue(EventTime.wholeDays(day, next).joinsDays)
        assertFalse(EventTime.wholeDays(day).joinsDays)
    }

    @Test
    fun anEventWithHoursJoinsItsDaysFromADayOn() {
        assertTrue(EventTime(at(14, 18), at(15, 18)).joinsDays)
        assertFalse(EventTime(at(14, 18), at(15, 17)).joinsDays)
        // A full day from midnight to midnight touches one date only.
        assertFalse(EventTime(at(14, 0), at(15, 0)).joinsDays)
    }

    @Test
    fun eventsThatOnlyMeetDoNotOverlap() {
        val morning = EventTime(at(14, 9), at(14, 10))
        assertFalse(morning.overlaps(EventTime(at(14, 10), at(14, 11))))
        assertTrue(morning.overlaps(EventTime(at(14, 9), at(14, 11))))
    }

    @Test
    fun wholeDaysClashOnlyWithWholeDays() {
        val morning = EventTime(at(14, 9), at(14, 10))
        val whole = EventTime.wholeDays(day)
        assertFalse(morning.clashesWith(whole))
        assertFalse(whole.clashesWith(morning))
        assertTrue(whole.clashesWith(EventTime.wholeDays(day, next)))
    }

    private fun at(
        day: Int,
        hour: Int,
    ) = LocalDateTime(2026, 10, day, hour, 0)
}
