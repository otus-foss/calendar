package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.ALEX_HOME
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class EventSearchTest {
    private val events = EventsDevice()
    private val server = events.server

    private val nina = Person("nina@home.test")
    private val eli = Person("eli@home.test")

    private suspend fun StoredEventSearch.titles(query: EventQuery): List<String> = find(query).first().map { it.title }

    private suspend fun StoredEventSearch.titles(text: String): List<String> = titles(EventQuery(text))

    private fun meeting(
        title: String,
        vararg guests: String,
        start: String = "2026-10-20T09:30:00",
    ) = stored(
        title,
        start = start,
        extra = arrayOf(people(organizer("alex@cal.test"), *guests.map { guest(it) }.toTypedArray())),
    )

    @Test
    fun everyWordStartsAWordOfTheTitleThePlaceTheNotesOrSomeone() =
        runTest {
            val room = buildJsonObject { putJsonObject("l") { put("name", "Blue room") } }
            server.putEvent(
                stored(
                    "Budget review",
                    extra = arrayOf("locations" to room, "description" to text("Bring the figures")),
                ),
            )
            server.putEvent(meeting("Lunch", "nina@home.test"))
            with(events) { synced() }
            val search = events.searching()

            assertEquals(listOf("Budget review"), search.titles("bud rev"))
            assertEquals(listOf("Budget review"), search.titles("BLUE figur"))
            assertEquals(listOf("Lunch"), search.titles("nina@home.test"))
            assertEquals(listOf("Lunch"), search.titles("lun nin"))
            assertEquals(emptyList(), search.titles("view"))
            assertEquals(emptyList(), search.titles("budget lunch"))
        }

    @Test
    fun accentsDoNotMatter() =
        runTest {
            server.putEvent(stored("Call Ruby König"))
            server.putEvent(stored("Cafe\u0301 Straße"))
            with(events) { synced() }
            val search = events.searching()

            assertEquals(listOf("Call Ruby König"), search.titles("Konig"))
            assertEquals(listOf("Call Ruby König"), search.titles("köni"))
            assertEquals(listOf("Cafe\u0301 Straße"), search.titles("café strasse"))
        }

    @Test
    fun aPickedPersonOrSeveralMustAllTakePart() =
        runTest {
            server.putEvent(meeting("Both", "nina@home.test", "eli@home.test"))
            server.putEvent(meeting("One", "NINA@home.test"))
            server.putEvent(stored("Alone"))
            with(events) { synced() }
            val search = events.searching()

            assertEquals(listOf("Both", "One"), search.titles(EventQuery(people = setOf(nina))))
            assertEquals(listOf("Both"), search.titles(EventQuery(people = setOf(nina, eli))))
        }

    @Test
    fun aHiddenCalendarIsSearchedOnlyWhenPicked() =
        runTest {
            val hidden = server.addCalendar("Hidden", "hidden", "isVisible" to flag(false))
            server.putEvent(stored("Kept"))
            server.putEvent(
                JsonObject(stored("Tucked") + ("calendarIds" to buildJsonObject { put(hidden, true) })),
            )
            with(events) { synced() }
            val search = events.searching()
            val picked = EventQuery(calendars = setOf(ALEX_HOME.copy(id = hidden)))

            assertEquals(emptyList(), search.titles("tucked"))
            assertEquals(listOf("Tucked"), search.titles(picked))
        }

    @Test
    fun aSeriesCountsOnceWithItsNextOccurrenceUnlessDaysAreNamed() =
        runTest {
            server.putEvent(stored("Weekly", start = "2026-09-02T09:30:00", extra = arrayOf(rule("weekly"))))
            server.putEvent(
                stored("Ended", start = "2020-03-04T09:30:00", extra = arrayOf(rule("weekly", "count" to number(3)))),
            )
            with(events) { synced() }
            val search = events.searching()

            val found = search.find(EventQuery(text = "e")).first() + search.find(EventQuery(text = "w")).first()
            val october = EventQuery(days = LocalDate(2026, 10, 1)..LocalDate(2026, 10, 31))

            assertEquals(
                listOf("2020-03-18T09:30:00", "2026-10-14T09:30:00"),
                found.map { it.key.recurrenceId },
            )
            assertEquals(4, search.titles(october).size)
        }

    @Test
    fun aSeriesThatStartsYearsAheadShowsItsFirstDate() =
        runTest {
            val first = "2039-10-14T09:30:00"
            server.putEvent(stored("Weekly", start = first, extra = arrayOf(rule("weekly"))))
            with(events) { synced() }

            assertEquals(
                listOf(first),
                events
                    .searching()
                    .find(EventQuery("weekly"))
                    .first()
                    .map { it.key.recurrenceId },
            )
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun anOpenSearchMovesOnWhenTheOccurrenceItShowsEnds() =
        runTest {
            server.putEvent(stored("Weekly", extra = arrayOf(rule("weekly"))))
            with(events) { synced() }
            var time = Instant.parse("2026-10-14T08:00:00Z")
            val clock =
                object : Clock {
                    override fun now(): Instant = time
                }
            val search = StoredEventSearch(events.calendars, DeviceClock(clock) { ZURICH }, EmptyCoroutineContext)
            var shown = emptyList<String?>()
            backgroundScope.launch {
                search.find(EventQuery("weekly")).collect { found -> shown = found.map { it.key.recurrenceId } }
            }
            runCurrent()
            assertEquals(listOf("2026-10-14T09:30:00"), shown)

            // 11:00 in Zurich, half an hour after the meeting ended.
            time = Instant.parse("2026-10-14T09:00:00Z")
            advanceTimeBy(2.minutes)

            assertEquals(listOf("2026-10-21T09:30:00"), shown)
        }

    @Test
    fun aColleagueWhoseAccountIsSharedCanStillBePicked() =
        runTest {
            events.device.alex
                .account("b", "nina@home.test", own = false)
                .addCalendar("Nina", "home")
            server.putEvent(meeting("Review", "nina@home.test"))
            with(events) { synced() }

            assertEquals(listOf(nina), events.searching().people.first())
        }

    @Test
    fun anOccurrenceWithWordsOfItsOwnIsFoundByThem() =
        runTest {
            val renamed = "2026-10-21T09:30:00" to JsonObject(mapOf("title" to text("Offsite")))
            server.putEvent(
                stored(
                    "Standup",
                    extra = arrayOf(rule("weekly"), "recurrenceOverrides" to JsonObject(mapOf(renamed))),
                ),
            )
            with(events) { synced() }
            val search = events.searching()

            assertEquals(
                listOf("2026-10-21T09:30:00"),
                search.find(EventQuery("offs")).first().map { it.key.recurrenceId },
            )
            assertEquals(
                listOf("2026-10-14T09:30:00"),
                search.find(EventQuery("stand")).first().map { it.key.recurrenceId },
            )
        }

    @Test
    fun aBlankQueryAndADeclinedInvitationFindNothing() =
        runTest {
            val declined = people(organizer("nina@home.test"), guest("alex@cal.test", "declined"))
            server.putEvent(stored("Declined", extra = arrayOf(declined)))
            server.putEvent(stored("Kept"))
            with(events) { synced() }
            val search = events.searching()

            assertEquals(emptyList(), search.titles(" "))
            assertEquals(emptyList(), search.titles("declined"))
        }

    @Test
    fun peopleOfMostEventsComeFirst() =
        runTest {
            server.putEvent(meeting("First", "eli@home.test"))
            server.putEvent(meeting("Second", "nina@home.test"))
            server.putEvent(meeting("Third", "nina@home.test"))
            with(events) { synced() }

            assertEquals(listOf(nina, eli), events.searching().people.first())
        }

    @Test
    fun anEmojiFindsOnlyWhatHasIt() =
        runTest {
            server.putEvent(stored("🎂 Birthday"))
            server.putEvent(stored("Planning"))
            with(events) { synced() }

            assertEquals(listOf("🎂 Birthday"), events.searching().titles("🎂"))
        }

    @Test
    fun aGuestOfOneDateOfASeriesIsOfferedAsAPerson() =
        runTest {
            val everyone = people(organizer("alex@cal.test"), guest("eli@home.test"))
            val override = JsonObject(mapOf("2026-10-21T09:30:00" to JsonObject(mapOf(everyone))))
            val extra = arrayOf(rule("weekly"), "recurrenceOverrides" to override)
            server.putEvent(stored("Standup", extra = extra))
            with(events) { synced() }

            assertEquals(
                listOf("eli@home.test"),
                events
                    .searching()
                    .people
                    .first()
                    .map { it.email },
            )
        }
}
