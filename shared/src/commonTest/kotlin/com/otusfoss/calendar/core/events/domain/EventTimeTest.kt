package com.otusfoss.calendar.core.events.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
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
        assertTrue(EventTime.wholeDays(day, next).joinsDays(TimeZone.UTC))
        assertFalse(EventTime.wholeDays(day).joinsDays(TimeZone.UTC))
    }

    @Test
    fun anEventWithHoursJoinsItsDaysFromADayOn() {
        assertTrue(EventTime(at(14, 18), at(15, 18)).joinsDays(TimeZone.UTC))
        assertFalse(EventTime(at(14, 18), at(15, 17)).joinsDays(TimeZone.UTC))
        // A full day from midnight to midnight touches one date only.
        assertFalse(EventTime(at(14, 0), at(15, 0)).joinsDays(TimeZone.UTC))
    }

    @Test
    fun aDayOfHoursJoinsAlsoWhenTheClocksGoBack() {
        // Zurich has 25 hours on 25 October 2026, so 24 hours from noon end at 11:00.
        assertTrue(EventTime(at(24, 12), at(25, 11)).joinsDays(TimeZone.of("Europe/Zurich")))
        assertFalse(EventTime(at(24, 12), at(25, 10)).joinsDays(TimeZone.of("Europe/Zurich")))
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
