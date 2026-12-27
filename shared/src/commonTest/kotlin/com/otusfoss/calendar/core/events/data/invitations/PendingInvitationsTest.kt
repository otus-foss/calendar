package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.NINA_ACCOUNT
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.rights
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class PendingInvitationsTest {
    @Test
    fun anInvitationWaitsWithItsOrganizer() =
        runTest {
            val device = TestDevice()
            device.account.putEvent(invitation("Fair planning"))

            val pending = invited(device).repository.pending.first()

            assertEquals(listOf(Person(RUBY, "Ruby Stein")), pending.map { it.organizer })
            assertEquals(
                null,
                pending
                    .single()
                    .event.occurrence.key.recurrenceId,
            )
        }

    @Test
    fun whatNeedsNoAnswerDoesNotWait() =
        runTest {
            val device = TestDevice()
            listOf(
                invitation("Accepted", answer = "accepted"),
                invitation("Declined", answer = "declined"),
                invitation("Mine", organizer = ME, me = "eli@cal.test"),
                invitation("Not asked", me = "eli@cal.test"),
                invitation("Ended", start = "2026-03-02T07:00:00"),
                invitation("Called off", more = arrayOf("status" to JsonPrimitive("cancelled"))),
            ).forEach(device.account::putEvent)

            assertEquals(emptyList(), invited(device).titles())
        }

    @Test
    fun anAliasAndAnAddressInAnotherCaseAreTheUser() =
        runTest {
            val device = TestDevice()
            device.account.addresses = listOf(ME, "weber@cal.test")
            device.account.putEvent(invitation("Alias", me = "weber@cal.test"))
            device.account.putEvent(invitation("Capitals", start = "2026-03-02T12:00:00", me = "Alex@CAL.test"))

            assertEquals(listOf("Alias", "Capitals"), invited(device).titles())
        }

    @Test
    fun twoLoginsInvitedToOneEventGetAnInvitationEach() =
        runTest {
            val device = TestDevice(ALEX, NINA)
            device.account.putEvent(invitation("Opening"))
            device.nina.accounts
                .getValue("a")
                .putEvent(invitation("Opening", me = "nina@home.test"))

            val accounts =
                invited(device)
                    .repository.pending
                    .first()
                    .map { it.event.occurrence.key.event.account }

            assertEquals(setOf(ALEX_ACCOUNT, NINA_ACCOUNT), accounts.toSet())
        }

    @Test
    fun aSeriesWaitsWithItsNextOccurrenceThatStillHappens() =
        runTest {
            val device = TestDevice()
            val overrides =
                mapOf(
                    "2026-03-02T10:00:00" to mapOf("status" to JsonPrimitive("cancelled")),
                    "2026-03-09T10:00:00" to mapOf("excluded" to JsonPrimitive(true)),
                )
            device.account.putEvent(
                invitation("Standup", start = "2026-02-02T10:00:00", more = series(overrides)),
            )

            val key =
                invited(device)
                    .repository.pending
                    .first()
                    .single()
                    .event.occurrence.key

            assertEquals("2026-03-16T10:00:00", key.recurrenceId)
        }

    @Test
    fun aSeriesThatIsOverDoesNotWait() =
        runTest {
            val device = TestDevice()
            device.account.putEvent(
                invitation("Course", start = "2026-02-02T10:00:00", more = series(count = 3)),
            )

            assertEquals(emptyList(), invited(device).titles())
        }

    @Test
    fun anAnsweredSeriesWaitsAgainForAnOccurrenceThatAsks() =
        runTest {
            val device = TestDevice()
            val asks = mapOf("participants/a/participationStatus" to JsonPrimitive("needs-action"))
            device.account.putEvent(
                invitation(
                    "Review",
                    start = "2026-02-02T10:00:00",
                    answer = "accepted",
                    more = series(mapOf("2026-03-23T10:00:00" to asks)),
                ),
            )

            val key =
                invited(device)
                    .repository.pending
                    .first()
                    .single()
                    .event.occurrence.key

            assertEquals("2026-03-23T10:00:00", key.recurrenceId)
        }

    @Test
    fun anAnsweredSeriesWaitsForADateThatMovedMoreThanAYearAhead() =
        runTest {
            val device = TestDevice()
            val moved =
                mapOf(
                    "participants/a/participationStatus" to JsonPrimitive("needs-action"),
                    "start" to JsonPrimitive("2027-03-15T10:00:00"),
                )
            device.account.putEvent(
                invitation("Review", answer = "accepted", more = series(mapOf("2026-03-09T10:00:00" to moved))),
            )

            assertEquals(listOf("Review"), invited(device).titles())
        }

    @Test
    fun aCalendarCountsOnlyWhereTheUserAddedItAndMayAnswer() =
        runTest {
            val device = TestDevice()
            val readOnly = JsonObject(rights(mayRead = false) + ("mayRSVP" to JsonPrimitive(true)))
            device.account.addCalendar("Team", "team", "myRights" to readOnly)
            device.account.addCalendar("Board", "board", "myRights" to rights(mayRead = false))
            device.account.addCalendar("Unused", "unused", "isSubscribed" to JsonPrimitive(false))
            listOf("team", "board", "unused").forEach {
                device.account.putEvent(invitation(it, calendar = it))
            }

            assertEquals(listOf("team"), invited(device).titles())
        }

    @Test
    fun theSoonestComesFirst() =
        runTest {
            val device = TestDevice()
            device.account.putEvent(invitation("Later", start = "2026-04-01T10:00:00"))
            device.account.putEvent(invitation("Sooner", start = "2026-03-03T10:00:00"))
            device.account.putEvent(invitation("Next year", start = "2027-05-01T10:00:00"))

            assertEquals(listOf("Sooner", "Later", "Next year"), invited(device).titles())
        }

    private fun series(
        overrides: Map<String, Map<String, JsonPrimitive>> = emptyMap(),
        count: Int? = null,
    ) = arrayOf(
        "recurrenceRule" to
            JsonObject(
                mapOf("frequency" to JsonPrimitive("weekly")) +
                    count?.let { mapOf("count" to JsonPrimitive(it)) }.orEmpty(),
            ),
        "recurrenceOverrides" to JsonObject(overrides.mapValues { JsonObject(it.value) }),
    )
}
