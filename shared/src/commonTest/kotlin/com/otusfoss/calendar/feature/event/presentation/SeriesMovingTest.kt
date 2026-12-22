package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.events.data.EventsDevice
import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.details
import com.otusfoss.calendar.core.events.data.flag
import com.otusfoss.calendar.core.events.data.listed
import com.otusfoss.calendar.core.events.data.rule
import com.otusfoss.calendar.core.events.data.stored
import com.otusfoss.calendar.core.events.data.text
import com.otusfoss.calendar.core.events.domain.SeriesScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** A series on Mondays and Wednesdays from 12 October, with the 19th cancelled and the 26th renamed. */
class SeriesMovingTest {
    private val events = EventsDevice()

    private val gym =
        stored(
            "Gym",
            start = "2026-10-12T09:30:00",
            extra =
                arrayOf(
                    rule(
                        "weekly",
                        "byDay" to JsonArray(listOf("mo", "we").map { JsonObject(mapOf("day" to text(it))) }),
                    ),
                    "recurrenceOverrides" to
                        JsonObject(
                            mapOf(
                                "2026-10-19T09:30:00" to JsonObject(mapOf("excluded" to flag(true))),
                                "2026-10-26T09:30:00" to JsonObject(mapOf("title" to text("Gym special"))),
                            ),
                        ),
                ),
        )

    /** Moves Wednesday the 14th to Thursday in the form, and lists October as days and titles. */
    private suspend fun moveToThursday(
        repository: StoredEventRepository,
        scope: SeriesScope,
    ): List<Pair<Int, String>> {
        val wednesday = repository.listed()[1]
        val details = repository.details(wednesday.key)
        val draft = FormDraft.editing(details).edited { movedTo(LocalDate(2026, 10, 15)) }
        repository.save(draft.eventDraft(wednesday.key, wednesday.calendar, details), scope)
        return repository.listed().map { it.time.start.date.day to it.title }
    }

    @Test
    fun allEventsAndExceptionsMoveByTheSameDay() =
        runTest {
            events.server.putEvent(gym, "s")
            val repository = with(events) { synced() }

            val moved = moveToThursday(repository, SeriesScope.All)

            assertEquals(listOf(13 to "Gym", 15 to "Gym", 22 to "Gym", 27 to "Gym special", 29 to "Gym"), moved)
        }

    @Test
    fun thisAndFutureEventsMoveByTheSameDayAndEarlierOnesStay() =
        runTest {
            events.server.putEvent(gym, "s")
            val repository = with(events) { synced() }

            val moved = moveToThursday(repository, SeriesScope.Following)

            assertEquals(listOf(12 to "Gym", 15 to "Gym", 22 to "Gym", 27 to "Gym special", 29 to "Gym"), moved)
        }
}
