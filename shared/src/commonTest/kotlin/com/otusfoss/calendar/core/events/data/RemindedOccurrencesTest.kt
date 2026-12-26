package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The reminders that come with a list of occurrences. The series are weekly, on Wednesdays at 09:30. */
class RemindedOccurrencesTest {
    private val events = EventsDevice()
    private val server = events.server

    private suspend fun EventRepository.remindersByStart(): List<Pair<LocalDateTime, List<Duration>>> =
        remindedOccurrences(OCTOBER).first().map { it.occurrence.time.start to it.reminders }

    private fun putStandup(vararg changedDates: Pair<String, JsonObject>) {
        val overrides = "recurrenceOverrides" to JsonObject(changedDates.toMap())
        server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), alerts(alert("-PT15M")), overrides)))
    }

    @Test
    fun eachDateOfASeriesHasItsOwnReminders() =
        runTest {
            putStandup(
                "2026-10-14T09:30:00" to JsonObject(mapOf(alerts(alert("-PT1H"), alert("-PT5M")))),
                "2026-10-21T09:30:00" to JsonObject(mapOf("excluded" to flag(true))),
                "2026-10-28T09:30:00" to JsonObject(mapOf("start" to text("2026-10-29T12:00:00"))),
            )
            val repository = with(events) { synced() }

            assertEquals(
                listOf(at(14, 9, 30) to listOf(5.minutes, 1.hours), at(29, 12) to listOf(15.minutes)),
                repository.remindersByStart(),
            )
        }

    @Test
    fun anEventThatUsesTheDefaultsHasThoseOfItsCalendarForItsKind() =
        runTest {
            val timed = "defaultAlertsWithTime" to JsonObject(mapOf("t" to alert("-PT10M")))
            val wholeDay = "defaultAlertsWithoutTime" to JsonObject(mapOf("d" to alert("-P1D")))
            server.addCalendar("Work", "work", timed, wholeDay)
            val inWork = "calendarIds" to JsonObject(mapOf("work" to flag(true)))
            val defaults = "useDefaultAlerts" to flag(true)
            val holiday = arrayOf("showWithoutTime" to flag(true), inWork, defaults)
            server.putEvent(stored("Review", extra = arrayOf(inWork, defaults)))
            server.putEvent(stored("Holiday", "2026-10-15T00:00:00", "P1D", zone = null, extra = holiday))
            val repository = with(events) { synced() }

            assertEquals(
                listOf(at(15, 0) to listOf(1.days), at(14, 9, 30) to listOf(10.minutes)),
                repository.remindersByStart(),
            )
        }
}
