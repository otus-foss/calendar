package com.otusfoss.calendar.core.events.data

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime

class EventLoadTest {
    private val events = EventsDevice()

    @Test
    fun aMonthOfTenThousandEventsReadsWithoutExpandingThemAll() =
        runTest {
            val first = LocalDate(2025, 10, 1)
            repeat(EVENTS) { index ->
                val start = first.plus(index % DAYS, DateTimeUnit.DAY).atTime(8 + index % 10, 0)
                val extra = if (index < SERIES) arrayOf(rule("weekly")) else emptyArray()
                events.server.putEvent(stored("Event $index", start = "$start:00", extra = extra))
            }
            val repository = with(events) { synced() }
            val shown = repository.listed().size

            // The best of a few against a limit several times what it takes, so a busy machine passes
            // and only a read that goes through every event does not.
            val best = List(RUNS) { measureTime { repository.listed() } }.min()

            assertTrue(shown > SERIES * 4, "shown: $shown")
            assertTrue(best < LIMIT, "took $best")
        }

    private companion object {
        const val EVENTS = 10_000
        const val SERIES = 300
        const val DAYS = 730
        const val RUNS = 5
        val LIMIT = 400.milliseconds
    }
}
