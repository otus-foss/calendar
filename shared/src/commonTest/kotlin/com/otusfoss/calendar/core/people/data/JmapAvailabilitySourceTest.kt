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

private val MARA = Person("mara@cal.test", "Mara König")
private val ELI = Person("eli@cal.test", "Eli Baum")
private val DAY = LocalDate(2026, 3, 2)..LocalDate(2026, 3, 2)

@OptIn(ExperimentalCoroutinesApi::class)
class JmapAvailabilitySourceTest {
    private val server =
        FakePeopleServer().apply {
            principals += principal("m", "Mara König", "mara@cal.test")
            busy["m"] = listOf(period("2026-03-02T09:00:00Z", "2026-03-02T10:00:00Z"))
        }

    @Test
    fun oneIsKnownAndOneIsNot() =
        runTest {
            val answer = source().of(listOf(MARA, ELI), DAY, ALEX_ACCOUNT)

            assertEquals(known("2026-03-02T10:00" to "2026-03-02T11:00"), answer[MARA])
            assertEquals(Availability.Unknown, answer[ELI])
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

            val answer = source().of(listOf(MARA), DAY, ALEX_ACCOUNT)

            val expected = known("2026-03-02T10:00" to "2026-03-02T12:00", "2026-03-02T14:00" to "2026-03-02T15:00")
            assertEquals(expected, answer[MARA])
        }

    @Test
    fun whatSomeoneAgreedToIsSaidApartFromTheRest() =
        runTest {
            server.busy["m"] =
                listOf(
                    period("2026-03-02T09:00:00Z", "2026-03-02T10:00:00Z", "confirmed"),
                    period("2026-03-02T10:00:00Z", "2026-03-02T11:00:00Z"),
                )

            val answer = source().of(listOf(MARA), DAY, ALEX_ACCOUNT)

            val times = known("2026-03-02T10:00" to "2026-03-02T12:00").times
            val confirmed = known("2026-03-02T10:00" to "2026-03-02T11:00").times
            assertEquals(Availability.Known(times, confirmed), answer[MARA])
        }

    @Test
    fun aDayTheClocksGoBackIsAskedWholeAndAPeriodKeepsItsLength() =
        runTest {
            val day = LocalDate(2026, 10, 25)
            server.busy["m"] = listOf(period("2026-10-25T00:30:00Z", "2026-10-25T01:30:00Z"))

            val answer = source().of(listOf(MARA), day..day, ALEX_ACCOUNT)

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
            assertEquals(known("2026-10-25T02:30" to "2026-10-25T03:30"), answer[MARA])
        }

    @Test
    fun aPersonAskedTwiceIsAskedOfTheServerOnce() =
        runTest {
            val again = Person("Mara@CAL.test")

            val answer = source().of(listOf(MARA, again), DAY, ALEX_ACCOUNT)

            assertEquals(answer[MARA], answer[again])
            assertEquals(1, server.spans.size)
        }

    @Test
    fun anAnswerIsKeptForAMinute() =
        runTest {
            val source = source()
            source.of(listOf(MARA, ELI), DAY, ALEX_ACCOUNT)
            val asked = server.methods.size

            source.of(listOf(MARA, ELI), DAY, ALEX_ACCOUNT)
            val atOnce = server.methods.size
            advanceTimeBy(61.seconds)
            source.of(listOf(MARA), DAY, ALEX_ACCOUNT)

            assertEquals(asked, atOnce)
            assertEquals(2, server.spans.size)
        }

    @Test
    fun aServerWithoutAvailabilityTellsNothing() =
        runTest {
            server.availability = false

            assertEquals(Availability.Unknown, source().of(listOf(MARA), DAY, ALEX_ACCOUNT)[MARA])
        }

    @Test
    fun aRefusalIsUnknownNotFree() =
        runTest {
            server.busy.clear()

            assertEquals(Availability.Unknown, source().of(listOf(MARA), DAY, ALEX_ACCOUNT)[MARA])
        }

    @Test
    fun aSlowServerIsUnknownAndAskedAgain() =
        runTest {
            val source = source()
            server.silent = true
            val whileSilent = source.of(listOf(MARA), DAY, ALEX_ACCOUNT)[MARA]
            server.silent = false

            val later = source.of(listOf(MARA), DAY, ALEX_ACCOUNT)[MARA]

            assertEquals(Availability.Unknown, whileSilent)
            assertEquals(known("2026-03-02T10:00" to "2026-03-02T11:00"), later)
        }

    @Test
    fun withoutADirectoryThoseWhoShareAreStillKnown() =
        runTest {
            server.directory = false

            val answer = source().of(listOf(MARA), DAY, ALEX_ACCOUNT)

            assertEquals(known("2026-03-02T10:00" to "2026-03-02T11:00"), answer[MARA])
        }

    private fun TestScope.source(): JmapAvailabilitySource {
        val connections = with(server) { connections(TestDevice(ALEX).logins) }
        return JmapAvailabilitySource(connections, NOW, testScheduler.timeSource)
    }

    private fun known(vararg times: Pair<String, String>) =
        Availability.Known(times.map { EventTime(LocalDateTime.parse(it.first), LocalDateTime.parse(it.second)) })
}
