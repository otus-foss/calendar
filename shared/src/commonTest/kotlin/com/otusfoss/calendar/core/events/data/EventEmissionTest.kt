package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.Occurrence
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** When the list of a month is told anew. */
@OptIn(ExperimentalCoroutinesApi::class)
class EventEmissionTest {
    private val events = EventsDevice()
    private val server = events.server

    private fun TestScope.told(repository: StoredEventRepository): List<List<Occurrence>> {
        val told = mutableListOf<List<Occurrence>>()
        backgroundScope.launch { repository.occurrences(OCTOBER).toList(told) }
        runCurrent()
        return told
    }

    @Test
    fun aChangeOfRemindersAloneIsTold() =
        runTest {
            server.putEvent(stored("Review"))
            val repository = with(events) { synced() }
            val told = told(repository)

            repository.edit(repository.titled("Review")) { it.copy(reminders = listOf(5.minutes)) }
            runCurrent()

            assertEquals(2, told.size)
            assertEquals(told[0], told[1])
        }

    @Test
    fun aChangeOutsideTheDaysIsNotTold() =
        runTest {
            server.putEvent(stored("Review"))
            server.putEvent(stored("Later", start = "2027-01-14T09:30:00"), "later")
            val repository = with(events) { synced() }
            val told = told(repository)

            server.putEvent(stored("Much later", start = "2027-01-15T09:30:00"), "later")
            events.calendars.sync.refresh()
            runCurrent()

            assertEquals(1, told.size)
        }

    @Test
    fun aNewZoneMovesTheTimes() =
        runTest {
            server.putEvent(stored("Review"))
            val repository = with(events) { synced() }
            val told = told(repository)

            events.zone = TimeZone.of("Asia/Tokyo")
            advanceTimeBy(6.seconds)
            runCurrent()

            assertEquals(listOf(at(14, 9, 30), at(14, 16, 30)), told.map { it.single().time.start })
        }
}
