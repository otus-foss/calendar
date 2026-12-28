package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.events.data.EventsDevice
import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.details
import com.otusfoss.calendar.core.events.data.flag
import com.otusfoss.calendar.core.events.data.listed
import com.otusfoss.calendar.core.events.data.rule
import com.otusfoss.calendar.core.events.data.stored
import com.otusfoss.calendar.core.events.data.text
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.calendar.core.events.domain.SeriesScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** A series on Mondays and Wednesdays from 12 October, with the 19th cancelled and the 26th renamed. */
class SeriesMovingTest {
    private val events = EventsDevice()

    private fun gym(vararg ends: Pair<String, JsonElement>) =
        stored(
            "Gym",
            start = "2026-10-12T09:30:00",
            extra =
                arrayOf(
                    rule(
                        "weekly",
                        "byDay" to JsonArray(listOf("mo", "we").map { JsonObject(mapOf("day" to text(it))) }),
                        *ends,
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
            events.server.putEvent(gym(), "s")
            val repository = with(events) { synced() }

            val moved = moveToThursday(repository, SeriesScope.All)

            assertEquals(listOf(13 to "Gym", 15 to "Gym", 22 to "Gym", 27 to "Gym special", 29 to "Gym"), moved)
        }

    @Test
    fun thisAndFutureEventsMoveByTheSameDayAndEarlierOnesStay() =
        runTest {
            events.server.putEvent(gym(), "s")
            val repository = with(events) { synced() }

            val moved = moveToThursday(repository, SeriesScope.Following)

            assertEquals(listOf(12 to "Gym", 15 to "Gym", 22 to "Gym", 27 to "Gym special", 29 to "Gym"), moved)
        }

    @Test
    fun aRuleThatEndsNamesTheDaysItIsMovedTo() =
        runTest {
            events.server.putEvent(gym("count" to JsonPrimitive(6)), "s")
            val repository = with(events) { synced() }
            val wednesday = repository.listed()[1]
            val details = repository.details(wednesday.key)

            val draft = FormDraft.editing(details).edited { movedTo(LocalDate(2026, 10, 15)) }
            val restored = FormDraft.decoded(draft.encoded())
            repository.save(draft.eventDraft(wednesday.key, wednesday.calendar, details), SeriesScope.All)

            val days = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)
            val moved = Repeat.Custom(1, RepeatUnit.Week, times = 6, days = days)
            assertEquals(moved, draft.form.repeat)
            assertEquals(draft, restored)
            assertEquals(moved, repository.details(repository.listed()[1].key).repeat)
        }

    /** Saves what [change] makes of the form of [date], and says which time the page of it then shows. */
    private suspend fun StoredEventRepository.pageAfter(
        date: Occurrence,
        scope: SeriesScope,
        change: EventForm.() -> EventForm,
    ): LocalDateTime? {
        val details = details(date.key)
        val draft = FormDraft.editing(details).edited(change)
        save(draft.eventDraft(date.key, date.calendar, details), scope)
        return event(date.key)
            .first()
            ?.occurrence
            ?.time
            ?.start
    }

    // The second date is moved to a Thursday by hand, and goes back when all dates change.
    @Test
    fun thePageOfAMovedDateFollowsItWhenAllEventsChange() =
        runTest {
            events.server.putEvent(stored("S", extra = arrayOf(rule("weekly"))), "s")
            val repository = with(events) { synced() }
            val onThursday = LocalDate(2026, 10, 22)
            repository.pageAfter(repository.listed()[1], SeriesScope.This) { movedTo(onThursday) }
            val page = repository.listed()[1]

            val later = repository.pageAfter(page, SeriesScope.All) { startingAt(LocalTime(13, 0)) }

            assertEquals(LocalDateTime(2026, 10, 21, 13, 0), later)
        }

    @Test
    fun thePageOfAMovedDateShowsNoOtherDateAfterAWeeksMove() =
        runTest {
            events.server.putEvent(stored("S", extra = arrayOf(rule("weekly"))), "s")
            val repository = with(events) { synced() }
            val onThursday = LocalDate(2026, 10, 22)
            repository.pageAfter(repository.listed()[1], SeriesScope.This) { movedTo(onThursday) }
            val page = repository.listed()[1]

            val nextWeek = repository.pageAfter(page, SeriesScope.All) { movedTo(LocalDate(2026, 10, 29)) }

            assertEquals(LocalDateTime(2026, 10, 28, 9, 30), nextWeek)
        }
}
