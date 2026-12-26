package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.events.domain.EventTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FreeTimesTest {
    private val morning = at(14, "07:00")
    private val meeting = slot(14, "11:00", "12:00")

    @Test
    fun theTimesClosestToTheEventsComeFirst() {
        val busy = listOf(slot(14, "11:00", "11:15"))

        val free = freeTimes(meeting, busy, morning).take(5).map { it.start }.toList()

        assertEquals(listOf("11:15", "11:30", "11:45", "10:00", "12:00").map { at(14, it) }, free)
    }

    @Test
    fun theEventsOwnTimeIsTheBestWhileItIsFree() {
        assertEquals(meeting, freeTimes(meeting, emptyList(), morning).first())
    }

    @Test
    fun ofTwoEquallyCloseTimesTheEarlierOneWins() {
        val busy = listOf(slot(14, "11:00", "11:15"))

        val free = freeTimes(slot(14, "11:00", "11:15"), busy, morning).take(2).toList()

        assertEquals(listOf(slot(14, "10:45", "11:00"), slot(14, "11:15", "11:30")), free)
    }

    @Test
    fun aDayFullOfEventsMovesOnToTheNextOne() {
        val busy = listOf(slot(14, "08:00", "18:00"))

        assertEquals(slot(15, "11:00", "12:00"), freeTimes(meeting, busy, morning).first())
    }

    @Test
    fun thereIsNoneWhenEveryDayIsFull() {
        val busy = (14..28).map { slot(it, "00:00", "23:45") }

        assertNull(freeTimes(meeting, busy, morning).firstOrNull())
    }

    @Test
    fun theSearchStopsTwoWeeksAhead() {
        val busy = (14..27).map { slot(it, "08:00", "18:00") }

        assertEquals(slot(28, "11:00", "12:00"), freeTimes(meeting, busy, morning).first())
        assertNull(freeTimes(meeting, busy + slot(28, "08:00", "18:00"), morning).firstOrNull())
    }

    @Test
    fun aTimeOverNoonIsFoundLikeAnyOther() {
        val busy = listOf(slot(14, "08:00", "11:30"), slot(14, "12:30", "18:00"))

        assertEquals(listOf(slot(14, "11:30", "12:30")), freeTimes(meeting, busy, morning).take(1).toList())
    }

    @Test
    fun timesThatHaveBegunAreLeftOut() {
        val free = freeTimes(meeting, emptyList(), now = at(14, "13:40")).first()

        assertEquals(slot(14, "13:45", "14:45"), free)
    }

    @Test
    fun aPastEventIsSearchedFromToday() {
        val free = freeTimes(slot(2, "11:00", "12:00"), emptyList(), now = morning).first()

        assertEquals(slot(14, "11:00", "12:00"), free)
    }

    @Test
    fun aMeetingLongerThanTheWorkingDayHasNoTime() {
        val long = slot(14, "07:00", "18:00")

        assertNull(freeTimes(long, emptyList(), morning).firstOrNull())
    }

    @Test
    fun aWholeDayEventHasNoTime() {
        val wholeDay = EventTime.wholeDays(LocalDate(2026, 10, 14))

        assertNull(freeTimes(wholeDay, emptyList(), morning).firstOrNull())
    }

    @Test
    fun theLastSlotEndsAtSix() {
        val late = slot(14, "19:00", "20:00")

        assertEquals(slot(14, "17:00", "18:00"), freeTimes(late, emptyList(), morning).first())
    }

    private fun slot(
        day: Int,
        from: String,
        to: String,
    ) = EventTime(at(day, from), at(day, to))

    private fun at(
        day: Int,
        time: String,
    ): LocalDateTime = LocalDate(2026, 10, day).atTime(LocalTime.parse(time))
}
