package com.otusfoss.calendar.core.events.presentation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ReminderLabelsTest {
    private fun one(reminder: Duration) = formatReminders(listOf(reminder))

    @Test
    fun noneAndTheStartHaveNamesOfTheirOwn() {
        assertEquals("None", formatReminders(emptyList()))
        assertEquals("At start time", one(Duration.ZERO))
    }

    @Test
    fun aTimeBeforeIsCountedInItsOwnUnit() {
        assertEquals("1 minute before", one(1.minutes))
        assertEquals("15 minutes before", one(15.minutes))
        assertEquals("1 hour before", one(60.minutes))
        assertEquals("2 hours before", one(2.hours))
        assertEquals("1 day before", one(24.hours))
        assertEquals("7 days before", one(7.days))
    }

    @Test
    fun aTimeBetweenUnitsNamesEach() {
        assertEquals("1 hour 30 minutes before", one(90.minutes))
        assertEquals("1 day 1 hour before", one(25.hours))
        assertEquals("30 seconds before", one(30.seconds))
    }

    @Test
    fun severalNameTheOneClosestToTheStartAndCountTheRest() {
        assertEquals("15 minutes before and 1 more", formatReminders(listOf(1.days, 15.minutes)))
        assertEquals("15 minutes before and 1 more", formatReminders(listOf(15.minutes, 1.days)))
        assertEquals("At start time and 2 more", formatReminders(listOf(1.hours, Duration.ZERO, 1.days)))
    }
}
