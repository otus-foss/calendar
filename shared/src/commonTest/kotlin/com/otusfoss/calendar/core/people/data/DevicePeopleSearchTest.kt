package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.events.data.invitations.NOW
import com.otusfoss.calendar.core.events.data.invitations.account
import com.otusfoss.calendar.core.events.data.invitations.participant
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class DevicePeopleSearchTest {
    private val device = TestDevice(ALEX, NINA)
    private val servers = mutableListOf<ServerPerson>()

    @Test
    fun everyWordStartsAWordOfTheNameOrAddressWithoutAccentsOrCase() =
        runTest {
            servers += ServerPerson("m.k@studio.test", "Mara König", contact = true)
            val search = search()

            val found =
                listOf(
                    "KON mar",
                    "könig",
                    "m.k@stu",
                    "ara",
                    "mara eli",
                ).map { search.search(it, emptySet()).size }

            assertEquals(listOf(1, 1, 1, 0, 0), found)
            assertEquals(emptyList(), search.search("  ", emptySet()))
        }

    @Test
    fun contactsComeFirstThenWhoWasMetMostAndLately() =
        runTest {
            servers += ServerPerson("sam.contact@studio.test", "Sam Contact", contact = true)
            servers += ServerPerson("sam.listed@studio.test", "Sam Listed")
            meet("Once long ago", "2025-01-05T10:00:00", "sam.old@studio.test" to "Sam Old")
            meet("Once lately", "2026-02-20T10:00:00", "sam.new@studio.test" to "Sam New")
            meet("First", "2026-02-02T10:00:00", "sam.often@studio.test" to "Sam Often")
            meet("Second", "2026-02-09T10:00:00", "sam.often@studio.test" to "Sam Often")

            val names = search().search("sam", emptySet()).map { it.name }

            assertEquals(listOf("Sam Contact", "Sam Often", "Sam New", "Sam Old", "Sam Listed"), names)
        }

    @Test
    fun anAddressIsOneRowUnderTheContactsNameAndTwoOfOneNameStayTwo() =
        runTest {
            servers += ServerPerson("alex.w@studio.test", "Alex Weber", contact = true)
            meet("Call", "2026-02-02T10:00:00", "Alex.W@studio.test" to "A. Weber", "aw@home.test" to "Alex Weber")

            val found = search().search("weber", emptySet())

            val expected = listOf(Person("alex.w@studio.test", "Alex Weber"), Person("aw@home.test", "Alex Weber"))
            assertEquals(expected, found)
        }

    @Test
    fun theUsersOwnAreTheAddressesAndTheLoginOfTheEventsAccount() =
        runTest {
            device.account.addresses = listOf("AW@cal.test", "weber@cal.test")
            servers += ServerPerson("Alex@cal.test", "Alex")
            meet("Call", "2026-02-02T10:00:00", "weber@cal.test" to "Alex", "alex.b@cal.test" to "Alex Berg")
            val search = search()

            val own = search.own(ALEX_ACCOUNT)

            assertEquals(setOf("alex@cal.test", "aw@cal.test", "weber@cal.test"), own)
            assertEquals(listOf("alex.b@cal.test"), search.search("alex", own).map { it.email })
        }

    @Test
    fun theUsersOtherAccountCanBeInvited() =
        runTest {
            meet("Call", "2026-02-02T10:00:00", "nina@home.test" to "Nina Rossi")
            val search = search()

            val found = search.search("nina", search.own(ALEX_ACCOUNT))

            assertEquals(listOf("nina@home.test"), found.map { it.email })
        }

    private fun meet(
        title: String,
        start: String,
        vararg people: Pair<String, String>,
    ) {
        val participants =
            people.withIndex().associate { (index, person) ->
                "p$index" to participant(person.first, "accepted", person.second)
            }
        device.account.putEvent(
            JsonObject(event(title) + ("start" to JsonPrimitive(start)) + ("participants" to JsonObject(participants))),
        )
    }

    private suspend fun TestScope.search(): DevicePeopleSearch {
        val calendars = start(device)
        calendars.sync.refresh()
        val accounts = StoredCalendarRepository(calendars, backgroundScope)
        runCurrent()
        return DevicePeopleSearch(
            calendars.events,
            accounts,
            servers = { servers },
            logins = { listOf(ALEX, NINA) },
            clock = NOW,
            work = EmptyCoroutineContext,
        )
    }
}
