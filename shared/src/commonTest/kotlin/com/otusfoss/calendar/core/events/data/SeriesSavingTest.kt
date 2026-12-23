package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

/** A weekly series on Wednesdays at 09:30: 14, 21, and 28 October. */
class SeriesSavingTest {
    private val events = EventsDevice()
    private val server = events.server

    private suspend fun StoredEventRepository.week(number: Int): Occurrence = listed()[number]

    private fun weekly(vararg extra: Pair<String, kotlinx.serialization.json.JsonElement>) {
        server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), *extra)), "s")
    }

    private fun serverSeries(): JsonObject = server.events.getValue("s")

    private suspend fun StoredEventRepository.answers(week: Int): List<Answer?> =
        details(week(week).key).people.map { it.answer }

    @Test
    fun thisEventAloneChangesAndCanChangeAgain() =
        runTest {
            weekly()
            val repository = with(events) { synced() }

            repository.edit(repository.week(1), SeriesScope.This) { it.copy(title = "Retro") }
            repository.edit(repository.week(1), SeriesScope.This) { it.copy(time = hour(22, 14)) }

            assertEquals(listOf("Standup", "Retro", "Standup"), repository.listed().map { it.title })
            assertEquals(listOf(hour(14, 9, 30), hour(22, 14), hour(28, 9, 30)), repository.listed().map { it.time })
            assertEquals("Standup", serverSeries().string("title"))
            assertEquals(
                listOf("2026-10-21T09:30:00"),
                serverSeries()
                    .getValue("recurrenceOverrides")
                    .jsonObject.keys
                    .toList(),
            )
        }

    @Test
    fun allEventsMoveByTheDifferenceAndTheOldKeyFollows() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            val second = repository.week(1).key

            repository.edit(repository.week(1)) { it.copy(time = hour(21, 11)) }

            assertEquals(listOf(hour(14, 11), hour(21, 11), hour(28, 11)), repository.listed().map { it.time })
            val followed = repository.event(second).first { it != null && it.occurrence.key != second }
            assertEquals(hour(21, 11), followed?.occurrence?.time)
            assertEquals("2026-10-21T11:00:00", followed?.occurrence?.key?.recurrenceId)
        }

    @Test
    fun aRuleChangedForAllReplacesTheOldOne() =
        runTest {
            weekly()
            val repository = with(events) { synced() }

            repository.edit(repository.week(0)) {
                it.copy(repeat = Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)))
            }

            assertEquals(listOf(14, 16, 21, 23, 28, 30), repository.listed().map { it.time.start.day })

            repository.edit(repository.week(0)) { it.copy(repeat = Repeat.Never) }

            assertEquals(listOf(14), repository.listed().map { it.time.start.day })
            assertNull(serverSeries()["recurrenceRule"])
        }

    @Test
    fun thisAndFutureEndsTheOldSeriesAndStartsANewOne() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            val second = repository.week(1).key

            val result = repository.edit(repository.week(1), SeriesScope.Following) { it.copy(title = "Retro") }

            assertEquals(ChangeResult.Saved, result)
            assertEquals(listOf("Standup", "Retro", "Retro"), repository.listed().map { it.title })
            assertEquals(2, server.events.size)
            val followed = repository.event(second).first { it?.occurrence?.title == "Retro" }
            assertEquals("Retro", followed?.occurrence?.title)
        }

    @Test
    fun thisAndFutureInAnotherCalendarLeavesTheEarlierEventsInTheirs() =
        runTest {
            server.addCalendar("Work", "work")
            weekly()
            val repository = with(events) { synced() }
            val before = repository.week(1).calendar
            val work = before.copy(id = "work")

            repository.edit(repository.week(1), SeriesScope.Following) { it.copy(calendar = work) }

            assertEquals(listOf(before, work, work), repository.listed().map { it.calendar })
            assertEquals(
                setOf(setOf(before.id), setOf("work")),
                server.events.values
                    .map { it.getValue("calendarIds").jsonObject.keys }
                    .toSet(),
            )
        }

    @Test
    fun aSplitTellsTheGuestsWhenOnlyTheReminderOrTheCalendarChanged() =
        runTest {
            server.addCalendar("Work", "work")
            weekly(people(organizer("alex@cal.test"), guest("nina@home.test")))
            server.putEvent(
                stored(
                    "Review",
                    "2026-10-15T09:30:00",
                    extra = arrayOf(rule("weekly"), people(organizer("alex@cal.test"), guest("eli@home.test"))),
                ),
            )
            val repository = with(events) { synced() }
            val sets = events.recordSets()

            repository.edit(repository.listed()[2], SeriesScope.Following) { it.copy(reminders = listOf(1.hours)) }
            val work = repository.listed()[3].calendar.copy(id = "work")
            repository.edit(repository.listed()[3], SeriesScope.Following) { it.copy(calendar = work) }

            assertEquals(listOf(true, true, true, true), sets.map { it.telling() })
        }

    @Test
    fun aSplitTellsTheGuestsOfALaterEventAlone() =
        runTest {
            val invited = people(organizer("alex@cal.test"), guest("nina@home.test"))
            val later = "2026-10-28T09:30:00" to JsonObject(mapOf(invited))
            weekly(
                "organizerCalendarAddress" to text("mailto:alex@cal.test"),
                "recurrenceOverrides" to JsonObject(mapOf(later)),
            )
            val repository = with(events) { synced() }
            val sets = events.recordSets()

            repository.edit(repository.week(1), SeriesScope.Following) { it.copy(reminders = listOf(1.hours)) }

            assertEquals(listOf(true, true), sets.map { it.telling() })
        }

    // A server sends a new event only to guests without an answer.
    @Test
    fun aSplitAsksTheGuestsOfTheNewSeriesAgain() =
        runTest {
            val guests = arrayOf(guest("nina@home.test", "accepted"), guest("eli@home.test", "declined"))
            weekly(people(organizer("alex@cal.test"), *guests))
            val repository = with(events) { synced() }

            repository.edit(repository.week(1), SeriesScope.Following) { it.copy(title = "Retro") }

            assertEquals(listOf(Answer.Accepted, Answer.Accepted, Answer.Declined), repository.answers(week = 0))
            assertEquals(listOf(Answer.Accepted, null, null), repository.answers(week = 1))
        }

    @Test
    fun undoingADeletionKeepsALaterChangeOfTheSeries() =
        runTest {
            weekly()
            val repository = with(events) { synced() }

            val held = repository.delete(repository.week(1).key, SeriesScope.This)
            repository.edit(repository.week(1), SeriesScope.This) { it.copy(title = "Retro") }
            held.undo()

            assertEquals(listOf("Standup", "Standup", "Retro"), repository.listed().map { it.title })
            val overrides = serverSeries().getValue("recurrenceOverrides").jsonObject
            assertEquals(listOf("2026-10-28T09:30:00"), overrides.keys.toList())
        }

    @Test
    fun aRefusedDeletionKeepsALaterChangeOfTheSeries() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            events.device.alex.offline = true
            repository.delete(repository.week(1).key, SeriesScope.This).send()
            repository.edit(repository.week(1), SeriesScope.This) { it.copy(title = "Retro") }

            var refusals = 1
            events.device.alex.setError = { _, _ -> "forbidden".takeIf { refusals-- > 0 } }
            events.device.alex.offline = false
            events.calendars.sendWaiting()

            assertEquals(listOf("Standup", "Standup", "Retro"), repository.listed().map { it.title })
            val overrides = serverSeries().getValue("recurrenceOverrides").jsonObject
            assertEquals(listOf("2026-10-28T09:30:00"), overrides.keys.toList())
        }

    @Test
    fun aCountIsSharedBetweenTheTwoHalves() =
        runTest {
            server.putEvent(stored("Course", extra = arrayOf(rule("weekly", "count" to JsonPrimitive(3)))), "c")
            val repository = with(events) { synced() }

            repository.edit(repository.week(1), SeriesScope.Following) { it.copy(title = "Advanced") }

            assertEquals(listOf("Course", "Advanced", "Advanced"), repository.listed().map { it.title })
            val later = server.events.values.first { it.string("title") == "Advanced" }
            assertEquals(JsonPrimitive(2), later.getValue("recurrenceRule").jsonObject["count"])
        }

    @Test
    fun thisAndFutureGoOutTogetherAfterBeingOffline() =
        runTest {
            weekly()
            val repository = with(events) { synced() }
            val second = repository.week(1)
            events.device.alex.offline = true

            assertEquals(
                ChangeResult.Waiting,
                repository.edit(second, SeriesScope.Following) { it.copy(time = hour(21, 14)) },
            )
            assertEquals(listOf(hour(14, 9, 30), hour(21, 14), hour(28, 14)), repository.listed().map { it.time })

            events.device.alex.offline = false
            events.calendars.sendWaiting()
            assertEquals(2, server.events.size)
            assertEquals(listOf(hour(14, 9, 30), hour(21, 14), hour(28, 14)), repository.listed().map { it.time })
        }

    @Test
    fun aSeriesWhoseFirstEventWasDeletedStillChangesAsAWhole() =
        runTest {
            val gone = "2026-10-14T09:30:00" to JsonObject(mapOf("excluded" to flag(true)))
            weekly("recurrenceOverrides" to JsonObject(mapOf(gone)))
            val repository = with(events) { synced() }

            repository.edit(repository.week(0)) { it.copy(title = "Retro", time = hour(21, 10)) }

            assertEquals(listOf("Retro", "Retro"), repository.listed().map { it.title })
            assertEquals(listOf(hour(21, 10), hour(28, 10)), repository.listed().map { it.time })
        }

    @Test
    fun aNewTimeForAllAsksAgainAlsoWhereOneEventWasAnswered() =
        runTest {
            val answered =
                "2026-10-21T09:30:00" to
                    JsonObject(mapOf("participants/p1/participationStatus" to text("accepted")))
            weekly(
                people(organizer("alex@cal.test"), guest("nina@home.test")),
                "recurrenceOverrides" to JsonObject(mapOf(answered)),
            )
            val repository = with(events) { synced() }

            repository.edit(repository.week(0)) { it.copy(time = hour(14, 15)) }

            val second = repository.details(repository.week(1).key)
            assertEquals(listOf(null), second.people.filterNot { it.organizer }.map { it.answer })
        }
}
