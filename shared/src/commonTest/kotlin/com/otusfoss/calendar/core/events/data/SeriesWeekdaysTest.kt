package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Repeat
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

private val JANUARY = LocalDate(2026, 1, 1)..LocalDate(2026, 1, 10)
private val JULY = LocalDate(2026, 7, 1)..LocalDate(2026, 7, 12)

/** A weekly series on Sundays at 22:30 UTC, which Zurich shows on Sundays in winter and Mondays in summer. */
class SeriesWeekdaysTest {
    private val events = EventsDevice()
    private val server = events.server

    private fun lateSundays() {
        val series = stored("Call", "2026-01-04T22:30:00", zone = "Etc/UTC", extra = arrayOf(rule("weekly")))
        server.putEvent(series, "s")
    }

    private suspend fun StoredEventRepository.first(days: LocalDateRange): EventDetails =
        details(listed(days).first().key)

    @Test
    fun aDateReadsItsRuleWithTheWeekdayItShows() =
        runTest {
            lateSundays()
            val repository = with(events) { synced() }

            assertEquals(Repeat.Weekly(setOf(DayOfWeek.SUNDAY)), repository.first(JANUARY).repeat)
            assertEquals(Repeat.Weekly(setOf(DayOfWeek.MONDAY)), repository.first(JULY).repeat)
        }

    @Test
    fun aWeekdayTickedOnSuchADateLeavesTheRulesOwnDaysWhereTheyWere() =
        runTest {
            lateSundays()
            val repository = with(events) { synced() }
            val july = repository.listed(JULY).first()

            repository.edit(july) {
                val days = (it.repeat as Repeat.Weekly).days
                it.copy(repeat = Repeat.Weekly(days + DayOfWeek.FRIDAY))
            }

            val written =
                server.events
                    .getValue("s")
                    .getValue("recurrenceRule")
                    .jsonObject
            assertEquals(
                setOf("su", "th"),
                written
                    .getValue("byDay")
                    .jsonArray
                    .mapNotNull { it.jsonObject.string("day") }
                    .toSet(),
            )
            assertEquals(listOf(3, 6, 10), repository.listed(JULY).map { it.time.start.day })
        }
}
