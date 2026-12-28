package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EventDeletingTest {
    private val events = EventsDevice()
    private val server = events.server

    private fun weekly(vararg extra: Pair<String, kotlinx.serialization.json.JsonElement>) {
        server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), *extra)), "s")
    }

    private suspend fun StoredEventRepository.days(): List<Int> = listed().map { it.time.start.day }

    @Test
    fun aDeletedEventIsGoneAtOnceAndCanComeBackUntilItIsSent() =
        runTest {
            server.putEvent(stored("Talk"))
            val repository = with(events) { synced() }
            val key = repository.titled("Talk").key

            val held = repository.delete(key)

            assertNull(repository.event(key).first())
            assertEquals(listOf("Talk"), server.titles())
            held.undo()
            assertEquals(listOf("Talk"), repository.listed().map { it.title })
            assertEquals(ChangeResult.Saved, repository.delete(key).send())
            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun thisEventLeavesTheOthers() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            val second = repository.listed()[1].key

            repository.delete(second, SeriesScope.This).send()

            assertEquals(listOf(14, 28), repository.days())
            assertNull(repository.event(second).first())
            assertEquals(1, server.events.size)
        }

    @Test
    fun thisAndFutureEndsTheSeriesBeforeIt() =
        runTest {
            weekly()
            val repository = with(events) { synced() }

            repository.delete(repository.listed()[1].key, SeriesScope.Following).send()

            assertEquals(listOf(14), repository.days())
            assertEquals(1, server.events.size)
        }

    @Test
    fun anUndoneEndOfASeriesStaysUndoneAfterAMoveMadeMeanwhile() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            val held = repository.delete(repository.listed()[1].key, SeriesScope.Following)
            repository.edit(repository.listed()[0]) { it.copy(time = hour(14, hour = 14)) }

            held.undo()

            assertEquals(listOf(14, 21, 28), repository.days())
            assertEquals(false, "until" in server.events.getValue("s")["recurrenceRule"].toString())
        }

    // Its scope was asked before another device ended the series, which keeps the first date.
    @Test
    fun aDateThatWentWithItsSeriesLeavesTheMeetingThatStays() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            val (first, second) = repository.listed().map { it.key }
            server.putEvent(stored("Standup"), "s")
            events.calendars.sync.refresh()

            repository.delete(second, SeriesScope.This).send()
            repository.delete(second, SeriesScope.Following).send()
            assertEquals(listOf(14), repository.days())

            repository.delete(first, SeriesScope.This).send()
            assertEquals(emptyList(), repository.days())
        }

    @Test
    fun allEventsOrFutureOnesFromTheFirstDeleteTheSeries() =
        runTest {
            weekly()
            server.putEvent(stored("Lesson", "2026-10-15T09:30:00", extra = arrayOf(rule("weekly"))))
            val repository = with(events) { synced() }

            repository.delete(repository.titled("Standup").key, SeriesScope.Following).send()
            repository.delete(repository.titled("Lesson").key, SeriesScope.All).send()

            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun theLastEventLeftTakesItsSeriesWithIt() =
        runTest {
            server.putEvent(stored("Course", extra = arrayOf(rule("weekly", "count" to JsonPrimitive(2)))))
            val repository = with(events) { synced() }

            repository.delete(repository.listed()[0].key, SeriesScope.This).send()
            repository.delete(repository.listed()[0].key, SeriesScope.This).send()

            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun theOneEventShownOfARuleWithinADayLeavesItsSeries() =
        runTest {
            val counted = rule("hourly", "interval" to number(8), "count" to number(20))
            val ending = rule("hourly", "interval" to number(8), "until" to text("2026-10-30T09:30:00"))
            server.putEvent(stored("Pills", extra = arrayOf(counted)))
            server.putEvent(stored("Drops", extra = arrayOf(ending)))
            val repository = with(events) { synced() }

            repository.delete(repository.titled("Pills").key, SeriesScope.This).send()
            repository.delete(repository.titled("Drops").key, SeriesScope.This).send()

            assertEquals(emptyList(), repository.listed())
            assertEquals(listOf("Pills", "Drops"), server.titles())
        }

    @Test
    fun anOccurrenceMovedToAnotherDayIsTheOneDeleted() =
        runTest {
            val moved = "2026-10-21T09:30:00" to JsonObject(mapOf("start" to text("2026-10-23T16:00:00")))
            weekly("recurrenceOverrides" to JsonObject(mapOf(moved)))
            val repository = with(events) { synced() }
            val second = repository.listed()[1]

            assertEquals(hour(23, 16), second.time)
            repository.delete(second.key, SeriesScope.This).send()

            assertEquals(listOf(14, 28), repository.days())
        }

    @Test
    fun deletingAnEventWithPeopleTellsThemThroughTheServer() =
        runTest {
            weekly(people(organizer("alex@cal.test"), guest("nina@home.test")))
            val repository = with(events) { synced() }
            val sets = events.recordSets()

            repository.delete(repository.listed()[1].key, SeriesScope.This).send()
            repository.delete(repository.listed()[0].key, SeriesScope.All).send()

            assertEquals(listOf(true, true), sets.map { it.telling() })
            val overrides = sets[0].patch().getValue("recurrenceOverrides").jsonObject
            assertEquals(
                setOf("excluded"),
                overrides.values
                    .single()
                    .jsonObject.keys,
            )
        }

    @Test
    fun offlineADeletionWaitsForTheServer() =
        runTest {
            server.putEvent(stored("Talk"))
            val repository = with(events) { synced() }
            events.device.alex.offline = true

            assertEquals(ChangeResult.Waiting, repository.delete(repository.titled("Talk").key).send())

            assertEquals(emptyList(), repository.listed())
            events.device.alex.offline = false
            events.calendars.sendWaiting()
            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun deletingWhatIsGoneDoesNothing() =
        runTest {
            server.putEvent(stored("Talk"))
            val repository = with(events) { synced() }
            val key = repository.titled("Talk").key
            repository.delete(key).send()

            assertEquals(ChangeResult.Saved, repository.delete(key, SeriesScope.This).send())
        }

    // The one date left lies more than a century after the start of its series.
    @Test
    fun deletingAnAddedDateLongAfterTheStartLeavesTheOthers() =
        runTest {
            val excluded = JsonObject(mapOf("excluded" to flag(true)))
            val added = JsonObject(emptyMap())
            val dates =
                mapOf(
                    "1920-01-05T09:30:00" to excluded,
                    "2026-10-14T09:30:00" to added,
                    "2026-10-21T09:30:00" to added,
                )
            val overrides = "recurrenceOverrides" to JsonObject(dates)
            server.putEvent(stored("Visit", "1920-01-05T09:30:00", extra = arrayOf(overrides)), "v")
            val repository = with(events) { synced() }

            repository.delete(repository.listed()[0].key, SeriesScope.This).send()

            assertEquals(listOf(21), repository.days())
        }
}
