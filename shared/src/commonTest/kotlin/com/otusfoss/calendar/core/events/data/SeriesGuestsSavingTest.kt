package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Person
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** A weekly series of Alex's, with a guest of one date and a guest of all of them. */
class SeriesGuestsSavingTest {
    private val events = EventsDevice()
    private val server = events.server
    private val eli = Person("eli@home.test")
    private val mara = Person("mara@studio.test")

    private suspend fun TestScope.weekly(vararg extra: Pair<String, JsonElement>): StoredEventRepository {
        server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), *extra)), "s")
        return with(events) { synced() }
    }

    private suspend fun StoredEventRepository.invite(
        week: Int,
        person: Person,
        scope: SeriesScope,
    ) = edit(listed()[week], scope) { it.copy(people = it.people + person) }

    private suspend fun StoredEventRepository.guests(week: Int): List<String> =
        details(listed()[week].key)
            .people
            .filterNot { it.organizer }
            .map { it.person.email }
            .sorted()

    @Test
    fun invitingToAllEventsKeepsTheGuestOfOneDate() =
        runTest {
            val repository = weekly()

            repository.invite(week = 1, eli, SeriesScope.This)
            repository.invite(week = 0, mara, SeriesScope.All)

            assertEquals(listOf(eli.email, mara.email), repository.guests(week = 1))
            assertEquals(listOf(mara.email), repository.guests(week = 0))
        }

    // As Stalwart stores it: the series has the organizer it added, the date its guest by path.
    @Test
    fun invitingToAllEventsKeepsAGuestTheServerStoredByPath() =
        runTest {
            val guest = JsonObject(mapOf("calendarAddress" to text("mailto:eli@home.test")))
            val date = "2026-10-21T09:30:00" to JsonObject(mapOf("participants/p1" to guest))
            val repository =
                weekly(
                    people(organizer("alex@cal.test")),
                    "organizerCalendarAddress" to text("mailto:alex@cal.test"),
                    "recurrenceOverrides" to JsonObject(mapOf(date)),
                )

            repository.invite(week = 0, mara, SeriesScope.All)

            assertEquals(listOf(eli.email, mara.email), repository.guests(week = 1))
            assertEquals(listOf(mara.email), repository.guests(week = 2))
        }

    @Test
    fun aGuestOfOneDateInvitedToAllEventsIsThereOnce() =
        runTest {
            val repository = weekly()

            repository.invite(week = 1, eli, SeriesScope.This)
            repository.invite(week = 0, eli, SeriesScope.All)

            assertEquals(listOf(eli.email), repository.guests(week = 1))
        }

    @Test
    fun thisAndFutureEventsKeepTheGuestOfALaterDate() =
        runTest {
            val repository = weekly()

            repository.invite(week = 2, eli, SeriesScope.This)
            repository.invite(week = 1, mara, SeriesScope.Following)

            assertEquals(listOf(eli.email, mara.email), repository.guests(week = 2))
            assertEquals(listOf(mara.email), repository.guests(week = 1))
            assertEquals(emptyList(), repository.guests(week = 0))
        }
}
