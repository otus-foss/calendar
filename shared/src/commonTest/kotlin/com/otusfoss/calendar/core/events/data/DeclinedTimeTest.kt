package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventQuery
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** A weekly class of someone else, on three Wednesdays, where the user answered the second by itself. */
class DeclinedTimeTest {
    private val events = EventsDevice()

    @Test
    fun aDeclinedEventThatDoesNotRepeatStaysAndDoesNotKeepTheUserBusy() =
        runTest {
            val declined = people(organizer("nina@home.test"), guest("alex@cal.test", "declined"))
            events.server.putEvent(stored("Gallery opening", extra = arrayOf(declined)))
            val opening = with(events) { synced() }.titled("Gallery opening")

            assertEquals(true, opening.declined)
            assertEquals(false, opening.busy)
        }

    @Test
    fun aDeclinedTimeOfASeriesStaysAndDoesNotKeepTheUserBusy() =
        runTest {
            val listed = classes(answer = "accepted", second = "declined").listed()

            assertEquals(listOf(false, true, false), listed.map { it.declined })
            assertEquals(listOf(true, false, true), listed.map { it.busy })
        }

    @Test
    fun aTimeDeclinedBeforeTheSeriesHasAnAnswerStaysToo() =
        runTest {
            val listed = classes(answer = "needs-action", second = "declined").listed()

            assertEquals(listOf(false, true, false), listed.map { it.declined })
            assertEquals(listOf(true, false, true), listed.map { it.awaitsAnswer })
        }

    @Test
    fun ofADeclinedSeriesOnlyTheTimeTheUserComesToShows() =
        runTest {
            val listed = classes(answer = "declined", second = "accepted").listed()

            assertEquals(listOf(SECOND), listed.map { it.key.recurrenceId })
            assertEquals(listOf(false), listed.map { it.declined })
        }

    @Test
    fun aSeriesDeclinedAltogetherDoesNotShow() =
        runTest {
            assertEquals(emptyList(), classes(answer = "declined", second = "declined").listed())
        }

    @Test
    fun aDeclinedTimeClashesWithNothing() =
        runTest {
            val repository = classes(answer = "accepted", second = "declined")
            val times = repository.listed().map { it.time }

            assertEquals(listOf(1, 0, 1), times.map { repository.clashes(it).first().size })
        }

    @Test
    fun theSearchPassesOverADeclinedTime() =
        runTest {
            classes(answer = "accepted", second = "declined")
            val day = LocalDate(2026, 10, 21)

            assertEquals(emptyList(), events.searching().find(EventQuery("pottery", days = day..day)).first())
        }

    private suspend fun TestScope.classes(
        answer: String,
        second: String,
    ): StoredEventRepository {
        val dates = mapOf(SECOND to JsonObject(mapOf("participants/p1/participationStatus" to text(second))))
        events.server.putEvent(
            stored(
                "Pottery class",
                extra =
                    arrayOf(
                        rule("weekly", "count" to number(3)),
                        people(organizer("nina@home.test"), guest("alex@cal.test", answer)),
                        "recurrenceOverrides" to JsonObject(dates),
                    ),
            ),
        )
        return with(events) { synced() }
    }
}

private const val SECOND = "2026-10-21T09:30:00"
