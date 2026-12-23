package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.testing.ALEX_HOME
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * A change for all events, or this and future ones, goes by person. Other apps and servers reuse a
 * key from date to date, so here every date's own guest is `p1`.
 */
class SeriesPeopleSavingTest {
    private val eli = Person("eli@home.test")
    private val mara = Person("mara@studio.test")
    private val scopes = listOf(SeriesScope.All, SeriesScope.Following)
    private val dates = listOf("2026-10-14", "2026-10-21", "2026-10-28", "2026-11-04").map { "${it}T09:30:00" }

    private val alex = arrayOf(people(organizer("alex@cal.test")), leads)

    private fun participant(
        person: Person,
        status: String = "needs-action",
    ) = JsonObject(
        mapOf("calendarAddress" to text("mailto:${person.email}"), "participationStatus" to text(status)),
    )

    private fun guestsOn(vararg own: Pair<Int, JsonObject>): Pair<String, JsonElement> =
        "recurrenceOverrides" to
            JsonObject(
                own.associate { (week, guest) -> dates[week] to JsonObject(mapOf("participants/p1" to guest)) },
            )

    private suspend fun TestScope.weekly(
        vararg extra: Pair<String, JsonElement>,
        events: EventsDevice = EventsDevice(),
    ): StoredEventRepository {
        events.server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), *extra)), "s")
        return with(events) { synced() }
    }

    private suspend fun StoredEventRepository.week(week: Int): Occurrence =
        listed(LocalDate(2026, 10, 1)..LocalDate(2026, 11, 8))[week]

    private suspend fun StoredEventRepository.people(week: Int) =
        details(week(week).key).people.filterNot { it.organizer }.sortedBy { it.person.email }

    private suspend fun StoredEventRepository.guests(week: Int) = people(week).map { it.person.email }

    private suspend fun StoredEventRepository.endLater(
        week: Int,
        scope: SeriesScope,
    ) = edit(week(week), scope) {
        it.copy(time = it.time.copy(end = LocalDateTime(it.time.start.date, LocalTime(11, 30))))
    }

    @Test
    fun removingOneDatesGuestLeavesAnotherDatesGuest() =
        runTest {
            scopes.forEach { scope ->
                val repository = weekly(*alex, guestsOn(1 to participant(eli), 2 to participant(mara)))

                repository.edit(repository.week(1), scope) { it.copy(people = emptyList()) }

                assertEquals(emptyList(), repository.guests(week = 1), "$scope")
                assertEquals(listOf(mara.email), repository.guests(week = 2), "$scope")
            }
        }

    @Test
    fun aLaterEndKeepsADatesGuestOnThatDateAndAsksThemAgain() =
        runTest {
            scopes.forEach { scope ->
                val repository = weekly(*alex, guestsOn(1 to participant(eli, "accepted")))

                repository.endLater(week = 1, scope)

                assertEquals(listOf(eli.email), repository.guests(week = 1), "$scope")
                assertEquals(null, repository.people(week = 1).single().answer, "$scope")
                assertEquals(emptyList(), repository.guests(week = 2), "$scope")
            }
        }

    // As the app writes a date's first guest before the server answered: the date holds everyone.
    @Test
    fun aSeriesWithoutPeopleGainsOnlyTheAddedGuest() =
        runTest {
            val owner = JsonObject(mapOf("owner" to flag(true)))
            val me = JsonObject(mapOf("calendarAddress" to text("mailto:alex@cal.test"), "roles" to owner))
            val everyone = JsonObject(mapOf("p1" to participant(eli), "p2" to me))
            val own = JsonObject(mapOf(dates[1] to JsonObject(mapOf("participants" to everyone))))
            scopes.forEach { scope ->
                val repository = weekly(leads, "recurrenceOverrides" to own)

                repository.edit(repository.week(1), scope) { it.copy(people = it.people + mara) }

                assertEquals(listOf(eli.email, mara.email), repository.guests(week = 1), "$scope")
                assertEquals(listOf(mara.email), repository.guests(week = 2), "$scope")
            }
        }

    @Test
    fun invitingADatesGuestToTheSeriesListsThemOnceThere() =
        runTest {
            scopes.forEach { scope ->
                val repository = weekly(*alex, guestsOn(2 to participant(eli), 3 to participant(mara)))

                repository.edit(repository.week(1), scope) { it.copy(people = it.people + eli) }

                assertEquals(listOf(eli.email), repository.guests(week = 2), "$scope")
                assertEquals(listOf(eli.email, mara.email), repository.guests(week = 3), "$scope")
            }
        }

    @Test
    fun aNewTimeForAllEventsAsksADatesGuestAgainAndNotTheOrganizer() =
        runTest {
            val events = EventsDevice()
            val repository = weekly(*alex, guestsOn(1 to participant(eli, "accepted")), events = events)
            val sets = events.recordSets()

            repository.endLater(week = 0, SeriesScope.All)

            assertEquals(listOf(true), sets.map { it.telling() })
            assertEquals(null, repository.people(week = 1).single().answer)
            val organizer = repository.details(repository.week(1).key).people.single { it.organizer }
            assertEquals(Answer.Accepted, organizer.answer)
        }

    // They answer after the app's last sync, so the change is made without knowing it.
    @Test
    fun anAnswerForADateOutlivesAChangeOfThatDate() =
        runTest {
            listOf(SeriesScope.This, SeriesScope.All).forEach { scope ->
                val events = EventsDevice()
                val repository = weekly(*alex, guestsOn(1 to participant(eli)), events = events)
                val answered = events.series() + guestsOn(1 to participant(eli, "accepted"))
                events.server.putEvent(JsonObject(answered), "s")

                repository.edit(repository.week(1), scope) { it.copy(title = "Retro") }
                events.calendars.sync.refresh()

                assertEquals("Retro", repository.week(1).title, "$scope")
                assertEquals(Answer.Accepted, repository.people(week = 1).single().answer, "$scope")
            }
        }

    @Test
    fun aSeriesInAnotherAccountInvitesADatesGuestFromThere() =
        runTest {
            val events = EventsDevice()
            val team = events.device.alex.account("b", "team@cal.test", own = false)
            team.addCalendar("Team", "team")
            val repository = weekly(*alex, guestsOn(1 to participant(eli)), events = events)

            repository.edit(repository.week(0)) {
                it.copy(calendar = CalendarKey(ALEX_HOME.account.copy(accountId = "b"), "team"))
            }

            val moved = team.events.values.single()
            assertNotEquals("uid-Standup", moved.string("uid"))
            assertEquals("mailto:team@cal.test", moved.string("organizerCalendarAddress"))
        }

    private fun EventsDevice.series(): JsonObject = server.events.getValue("s")

    private companion object {
        val leads = "organizerCalendarAddress" to text("mailto:alex@cal.test")
    }
}
