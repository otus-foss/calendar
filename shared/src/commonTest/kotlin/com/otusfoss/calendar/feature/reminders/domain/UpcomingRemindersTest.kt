package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.data.EventsDevice
import com.otusfoss.calendar.core.events.data.ZURICH
import com.otusfoss.calendar.core.events.data.alert
import com.otusfoss.calendar.core.events.data.alerts
import com.otusfoss.calendar.core.events.data.at
import com.otusfoss.calendar.core.events.data.edit
import com.otusfoss.calendar.core.events.data.hour
import com.otusfoss.calendar.core.events.data.listed
import com.otusfoss.calendar.core.events.data.rule
import com.otusfoss.calendar.core.events.data.stored
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.RemindedOccurrence
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

class UpcomingRemindersTest {
    private val events = EventsDevice()
    private val clock =
        DeviceClock(
            object : Clock {
                override fun now(): Instant = at(20, 8).toInstant(ZURICH)
            },
        ) { ZURICH }

    @Test
    fun allDatesOfASeriesAreReadAtOnce() =
        runTest {
            val daily = arrayOf(rule("daily"), alerts(alert("-P1D")))
            events.server.putEvent(stored("Standup", extra = daily))
            val counted = CountedReadings(with(events) { synced() })

            val due = counted.reminders(clock).map { it.at.toLocalDateTime(ZURICH) }

            // The clocks go back on 25 October, and the reminders keep their time.
            assertEquals((19..26).map { at(it, 9, 30) }, due)
            assertEquals(1, counted.lists)
            assertEquals(0, counted.pages)
        }

    // Each date takes the key of the next one, and an open page follows the edited date from the old key.
    @Test
    fun aSeriesMovedByAWeekKeepsTheRemindersOfEachDate() =
        runTest {
            val ownReminder = JsonObject(mapOf(alerts(alert("-PT5M"))))
            val overrides = "recurrenceOverrides" to JsonObject(mapOf("2026-10-21T09:30:00" to ownReminder))
            val weekly = arrayOf(rule("weekly"), alerts(alert("-PT15M")), overrides)
            events.server.putEvent(stored("Standup", extra = weekly))
            val repository = with(events) { synced() }

            repository.edit(repository.listed()[1]) { it.copy(time = hour(28, 9, 30)) }

            // The date with its own reminder is on 28 October now, and the one before it took its place.
            assertEquals(listOf(at(21, 9, 15)), repository.reminders(clock).map { it.at.toLocalDateTime(ZURICH) })
        }

    private class CountedReadings(
        private val events: EventRepository,
    ) : EventRepository by events {
        var lists = 0
            private set
        var pages = 0
            private set

        override fun remindedOccurrences(days: LocalDateRange): Flow<List<RemindedOccurrence>> =
            events.remindedOccurrences(days).onStart { lists++ }

        override fun event(key: OccurrenceKey): Flow<EventDetails?> = events.event(key).onStart { pages++ }
    }
}
