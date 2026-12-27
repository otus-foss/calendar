package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.events.data.invitations.NOW
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.TestDevice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

private val RUBY = Person("ruby@cal.test", "Ruby Stein")
private val ELI = Person("eli@cal.test", "Eli Baum")
private val DAY = LocalDate(2026, 3, 2)..LocalDate(2026, 3, 2)

@OptIn(ExperimentalCoroutinesApi::class)
class JmapAvailabilitySourceTest {
    private val server =
        FakePeopleServer().apply {
            principals += principal("m", "Ruby Stein", "ruby@cal.test")
            busy["m"] = listOf(period("2026-03-02T09:00:00Z", "2026-03-02T10:00:00Z"))
        }

    @Test
    fun oneIsKnownAndOneIsNot() =
        runTest {
            val answer = source().of(listOf(RUBY, ELI), DAY, ALEX_ACCOUNT)

            assertEquals(known("2026-03-02T10:00" to "2026-03-02T11:00"), answer[RUBY])
            assertEquals(Availability.Unknown, answer[ELI])
        }

    @Test
    fun aPeriodThatEndsBeforeItStartsLeavesThePersonUnknown() =
        runTest {
            server.busy["m"] = listOf(period("2026-03-02T10:00:00Z", "2026-03-02T09:00:00Z"))

            val answer = source().of(listOf(RUBY), DAY, ALEX_ACCOUNT)

            assertEquals(Availability.Unknown, answer[RUBY])
        }

    @Test
    fun periodsThatOverlapOrTouchAreOneAndTentativeCounts() =
        runTest {
            server.busy["m"] =
                listOf(
                    period("2026-03-02T13:00:00Z", "2026-03-02T14:00:00Z"),
                    period("2026-03-02T09:00:00Z", "2026-03-02T10:00:00Z"),
                    period("2026-03-02T10:00:00Z", "2026-03-02T11:00:00Z", "tentative"),
                    period("2026-03-02T10:15:00Z", "2026-03-02T10:30:00Z"),
                )

            val answer = source().of(listOf(RUBY), DAY, ALEX_ACCOUNT)

            val expected = known("2026-03-02T10:00" to "2026-03-02T12:00", "2026-03-02T14:00" to "2026-03-02T15:00")
            assertEquals(expected, answer[RUBY])
        }

    @Test
    fun whatSomeoneAgreedToIsSaidApartFromTheRest() =
        runTest {
            server.busy["m"] =
                listOf(
                    period("2026-03-02T09:00:00Z", "2026-03-02T10:00:00Z", "confirmed"),
                    period("2026-03-02T10:00:00Z", "2026-03-02T11:00:00Z"),
                )

            val answer = source().of(listOf(RUBY), DAY, ALEX_ACCOUNT)

            val times = known("2026-03-02T10:00" to "2026-03-02T12:00").times
            val confirmed = known("2026-03-02T10:00" to "2026-03-02T11:00").times
            assertEquals(Availability.Known(times, confirmed), answer[RUBY])
        }

    @Test
    fun aDayTheClocksGoBackIsAskedWholeAndAPeriodKeepsItsLength() =
        runTest {
            val day = LocalDate(2026, 10, 25)
            server.busy["m"] = listOf(period("2026-10-25T00:30:00Z", "2026-10-25T01:30:00Z"))

            val answer = source().of(listOf(RUBY), day..day, ALEX_ACCOUNT)

            assertEquals(
                "2026-10-24T22:00:00Z",
                server.spans
                    .single()
                    .getValue("utcStart")
                    .jsonPrimitive.content,
            )
            assertEquals(
                "2026-10-25T23:00:00Z",
                server.spans
                    .single()
                    .getValue("utcEnd")
                    .jsonPrimitive.content,
            )
            assertEquals(known("2026-10-25T02:30" to "2026-10-25T03:30"), answer[RUBY])
        }

    @Test
    fun aPersonAskedTwiceIsAskedOfTheServerOnce() =
        runTest {
            val again = Person("Ruby@CAL.test")

            val answer = source().of(listOf(RUBY, again), DAY, ALEX_ACCOUNT)

            assertEquals(answer[RUBY], answer[again])
            assertEquals(1, server.spans.size)
        }

    @Test
    fun anAnswerIsKeptForAMinute() =
        runTest {
            val source = source()
            source.of(listOf(RUBY, ELI), DAY, ALEX_ACCOUNT)
            val asked = server.methods.size

            source.of(listOf(RUBY, ELI), DAY, ALEX_ACCOUNT)
            val atOnce = server.methods.size
            advanceTimeBy(61.seconds)
            source.of(listOf(RUBY), DAY, ALEX_ACCOUNT)

            assertEquals(asked, atOnce)
            assertEquals(2, server.spans.size)
        }

    @Test
    fun aServerWithoutAvailabilityTellsNothing() =
        runTest {
            server.availability = false

            assertEquals(Availability.Unknown, source().of(listOf(RUBY), DAY, ALEX_ACCOUNT)[RUBY])
        }

    @Test
    fun aRefusalIsUnknownNotFree() =
        runTest {
            server.busy.clear()

            assertEquals(Availability.Unknown, source().of(listOf(RUBY), DAY, ALEX_ACCOUNT)[RUBY])
        }

    @Test
    fun aSlowServerIsUnknownAndAskedAgain() =
        runTest {
            val source = source()
            server.silent = true
            val whileSilent = source.of(listOf(RUBY), DAY, ALEX_ACCOUNT)[RUBY]
            server.silent = false

            val later = source.of(listOf(RUBY), DAY, ALEX_ACCOUNT)[RUBY]

            assertEquals(Availability.Unknown, whileSilent)
            assertEquals(known("2026-03-02T10:00" to "2026-03-02T11:00"), later)
        }

    @Test
    fun withoutADirectoryThoseWhoShareAreStillKnown() =
        runTest {
            server.directory = false

            val answer = source().of(listOf(RUBY), DAY, ALEX_ACCOUNT)

            assertEquals(known("2026-03-02T10:00" to "2026-03-02T11:00"), answer[RUBY])
        }

    private fun TestScope.source(): JmapAvailabilitySource {
        val connections = with(server) { connections(TestDevice(ALEX).logins) }
        return JmapAvailabilitySource(connections, NOW, testScheduler.timeSource)
    }

    private fun known(vararg times: Pair<String, String>) =
        Availability.Known(times.map { EventTime(LocalDateTime.parse(it.first), LocalDateTime.parse(it.second)) })
}
