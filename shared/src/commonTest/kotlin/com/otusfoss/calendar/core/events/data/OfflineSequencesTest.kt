package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.testing.FakeAccount
import com.otusfoss.calendar.testing.asStored
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Whatever two changes of one series are made after each other without a connection, the server ends
 * with what the app showed. Each is a weekly series with Eli, in Room 1, that starts on 14 October.
 */
class OfflineSequencesTest {
    private val eli = Person("eli@home.test")
    private val ruby = Person("ruby@studio.test")

    private val steps =
        listOf(
            change("name the second", SECOND, SeriesScope.This) { it.copy(title = "Retro") },
            change("name it back", SECOND, SeriesScope.This) { it.copy(title = "Standup") },
            change("move the second", SECOND, SeriesScope.This) { it.copy(time = it.time.at(14)) },
            change("move it back", SECOND, SeriesScope.This) { it.copy(time = it.time.at(9, 30)) },
            change("put the second on the roof", SECOND, SeriesScope.This) { it.copy(place = "Roof") },
            change("take its place off", SECOND, SeriesScope.This) { it.copy(place = "") },
            change("invite Ruby to the second", SECOND, SeriesScope.This) { it.copy(people = it.people + ruby) },
            change("take Ruby off the second", SECOND, SeriesScope.This) { it.copy(people = it.people - ruby) },
            change("take Eli off the second", SECOND, SeriesScope.This) { it.copy(people = it.people - eli) },
            change("name the third", THIRD, SeriesScope.This) { it.copy(title = "Review") },
            step("delete the third") { delete(weeks()[THIRD].key, SeriesScope.This).send() },
            change("name all", FIRST) { it.copy(title = "Sync") },
            change("move all by the second", SECOND) { it.copy(time = it.time.at(16)) },
            change("put all in the cafe", SECOND) { it.copy(place = "Cafe") },
            change("invite Ruby to all", FIRST) { it.copy(people = it.people + ruby) },
            change("take Ruby off all", SECOND) { it.copy(people = it.people - ruby) },
            change("take Eli off all", FIRST) { it.copy(people = it.people - eli) },
        )

    @Test
    fun aSeriesWithoutChanges() = assertEveryPair(emptyMap())

    @Test
    fun aSeriesWithOneRenamedDate() = assertEveryPair(mapOf("title" to text("Planning")))

    @Test
    fun aSeriesWithAGuestOfOneDate() =
        assertEveryPair(
            mapOf(
                "participants/p9" to
                    JsonObject(
                        mapOf(
                            "calendarAddress" to text("mailto:${ruby.email}"),
                            "participationStatus" to text("accepted"),
                        ),
                    ),
            ),
        )

    private fun assertEveryPair(second: Map<String, JsonElement>) {
        val wrong =
            steps
                .flatMap { first -> steps.map { listOf(first, it) } }
                .mapNotNull { sequence -> differenceAfter(sequence, second) }
        assertEquals("", wrong.joinToString("\n\n"))
    }

    /** What the app showed and what the server made of it, or null when they are the same. */
    private fun differenceAfter(
        sequence: List<Step>,
        second: Map<String, JsonElement>,
    ): String? {
        var difference: String? = null
        runTest {
            val events = EventsDevice()
            events.server.putEvent(weekly(second), "s")
            val repository = with(events) { synced() }
            events.device.alex.offline = true
            sequence.forEach { it.make(repository) }
            val shown = repository.shown()

            events.device.alex.offline = false
            val left = events.calendars.sendWaiting()
            events.calendars.sync.refresh()
            assertFalse(left || events.calendars.hasWaiting, "changes still wait to be sent")

            val sent = fresh(events.server).shown()
            val names = sequence.joinToString(", then ") { it.name }
            if (sent != shown) difference = "$names\n  shown $shown\n  sent  $sent"
        }
        return difference
    }

    /** Another device that reads what [server] holds. */
    private suspend fun TestScope.fresh(server: FakeAccount): StoredEventRepository {
        val other = EventsDevice()
        server.events.forEach { (id, event) -> other.server.putEvent(event, id) }
        return with(other) { synced() }
    }

    private fun weekly(second: Map<String, JsonElement>): JsonObject {
        val room = JsonObject(mapOf("l1" to JsonObject(mapOf("name" to text("Room 1")))))
        val series =
            stored(
                "Standup",
                extra =
                    arrayOf(
                        rule("weekly"),
                        people(organizer("alex@cal.test"), guest(eli.email, "accepted")),
                        "organizerCalendarAddress" to text("mailto:alex@cal.test"),
                        "locations" to room,
                        "recurrenceOverrides" to JsonObject(mapOf("2026-10-21T09:30:00" to JsonObject(second))),
                    ),
            )
        return checkNotNull(series.asStored())
    }

    private suspend fun StoredEventRepository.shown(): List<String> =
        weeks().map { occurrence ->
            picked(occurrence.key)
            val guests = details(occurrence.key).people.filterNot { it.organizer }
            val answers = guests.map { "${it.person.email} ${it.answer}" }.sorted()
            "${occurrence.title} ${occurrence.time.start} ${occurrence.place} $answers"
        }

    private suspend fun StoredEventRepository.weeks() = listed(OCTOBER.start..LocalDate(2026, 11, 8))

    private fun EventTime.at(
        hour: Int,
        minute: Int = 0,
    ) = EventTime(start.date.atTime(hour, minute), start.date.atTime(hour + 1, minute))

    private fun change(
        name: String,
        week: Int,
        scope: SeriesScope = SeriesScope.All,
        edit: (EventDraft) -> EventDraft,
    ) = step(name) { edit(weeks()[week], scope, edit) }

    private fun step(
        name: String,
        make: suspend StoredEventRepository.() -> Unit,
    ) = Step(name, make)

    private class Step(
        val name: String,
        val make: suspend StoredEventRepository.() -> Unit,
    )

    private companion object {
        const val FIRST = 0
        const val SECOND = 1
        const val THIRD = 2
    }
}
