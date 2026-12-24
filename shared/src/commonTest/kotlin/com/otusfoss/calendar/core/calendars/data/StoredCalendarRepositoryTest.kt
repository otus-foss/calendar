package com.otusfoss.calendar.core.calendars.data

import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.rights
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StoredCalendarRepositoryTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    /** A started app that has synced once, and its repository. */
    private suspend fun TestScope.synced(): StoredCalendarRepository {
        val calendars = start(device)
        calendars.sync.refresh()
        return StoredCalendarRepository(calendars, backgroundScope)
    }

    private suspend fun StoredCalendarRepository.accounts(
        until: (List<CalendarAccount>) -> Boolean = { true },
    ): List<CalendarAccount> = accounts.first { it != null && until(it) }.orEmpty()

    private suspend fun StoredCalendarRepository.calendar(
        key: CalendarKey,
        until: (UserCalendar) -> Boolean = { true },
    ): UserCalendar =
        accounts { list -> list.flatMap { it.calendars }.any { it.key == key && until(it) } }
            .flatMap { it.calendars }
            .first { it.key == key }

    @Test
    fun theUsersOwnAccountComesFirstUnderTheNameOfTheLogin() =
        runTest {
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            shared.readOnly = true
            shared.addCalendar("Team", "team")
            server.addCalendar("Work", "work", "sortOrder" to JsonPrimitive(1))
            server.addCalendar("Birthdays", "birthdays", "color" to JsonPrimitive("teal"))
            val accounts = synced().accounts()

            assertEquals(listOf("Alex", "nina@cal.test"), accounts.map { it.name })
            assertEquals(listOf("Birthdays", "Home", "Work"), accounts[0].calendars.map { it.name })
            assertEquals("teal", accounts[0].calendars[0].color)
            assertEquals(listOf("alex@cal.test"), accounts[0].addresses)
            assertEquals(CalendarAccess.Full, accounts[0].calendars[1].access)
            assertEquals(CalendarAccess(), accounts[1].calendars.single().access)
        }

    @Test
    fun aCalendarCanBeAddedWhereTheServerSaysSoAndTheAccountTakesChanges() =
        runTest {
            device.alex.account("b", "eli@cal.test", own = false).apply {
                mayCreateCalendar = false
                addCalendar("Team", "team")
            }
            device.alex.account("c", "nina@cal.test", own = false).apply {
                readOnly = true
                addCalendar("Trips", "trips")
            }

            val creatable = synced().accounts().filter { it.mayCreateCalendar }

            assertEquals(listOf("Alex"), creatable.map { it.name })
        }

    @Test
    fun anAccountWithoutCalendarsStaysWhereOneCanBeAdded() =
        runTest {
            server.calendars.clear()
            device.alex.account("b", "eli@cal.test", own = false).mayCreateCalendar = false
            device.alex.account("c", "nina@cal.test", own = false).readOnly = true
            val repository = synced()

            assertEquals(listOf(ALEX_ACCOUNT to emptyList()), repository.accounts().map { it.key to it.calendars })
            assertEquals(ChangeResult.Saved, repository.create(ALEX_ACCOUNT, "Work", "red"))

            val filled = repository.accounts { it.single().calendars.isNotEmpty() }.single()
            assertEquals(listOf("Work"), filled.calendars.map { it.name })
        }

    @Test
    fun anAccountShowsWithoutCalendarsOnlyOnceTheyWereRead() =
        runTest {
            device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "Calendar/get" } }

            assertEquals(emptyList(), synced().accounts())
        }

    @Test
    fun anAccountThatLostItsLastCalendarIsNotShownAlone() =
        runTest {
            val calendars = start(device)
            val repository = StoredCalendarRepository(calendars, backgroundScope)
            calendars.sync.refresh()
            assertFalse(repository.removed(ALEX_ACCOUNT).first())

            server.calendars.clear()
            calendars.sync.refresh()

            assertTrue(repository.removed(ALEX_ACCOUNT).first())
            assertEquals(ALEX_ACCOUNT, repository.accounts { it.single().calendars.isEmpty() }.single().key)
        }

    @Test
    fun aRenameShowsAtOnceAndReachesTheServer() =
        runTest {
            val repository = synced()

            assertEquals(ChangeResult.Saved, repository.rename(ALEX_HOME, "Family"))

            assertEquals("Family", repository.calendar(ALEX_HOME) { it.name == "Family" }.name)
            assertEquals(JsonPrimitive("Family"), server.calendars.getValue("home")["name"])
        }

    @Test
    fun aRefusedRenameIsTakenBack() =
        runTest {
            val repository = synced()
            device.alex.setError = { _, _ -> "forbidden" }

            assertEquals(ChangeResult.Refused, repository.rename(ALEX_HOME, "Family"))

            assertEquals("Home", repository.calendar(ALEX_HOME) { it.name == "Home" }.name)
        }

    @Test
    fun aColorIsSetAndTakenAway() =
        runTest {
            val repository = synced()

            repository.recolor(ALEX_HOME, "#3d6fe3")
            assertEquals("#3d6fe3", repository.calendar(ALEX_HOME) { it.color != null }.color)
            repository.recolor(ALEX_HOME, null)

            assertEquals(null, repository.calendar(ALEX_HOME) { it.color == null }.color)
        }

    @Test
    fun showingASharedCalendarSubscribesToIt() =
        runTest {
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            shared.addCalendar("Team", "team", "isSubscribed" to JsonPrimitive(false))
            val repository = synced()
            val team = CalendarKey(ALEX_ACCOUNT.copy(accountId = "b"), "team")
            assertEquals(false, repository.calendar(team).shown)

            repository.setShown(team, true)

            assertEquals(true, repository.calendar(team) { it.shown }.shown)
            assertEquals(JsonPrimitive(true), shared.calendars.getValue("team")["isSubscribed"])
        }

    @Test
    fun hidingACalendarKeepsItSubscribed() =
        runTest {
            val repository = synced()

            repository.setShown(ALEX_HOME, false)

            assertEquals(false, repository.calendar(ALEX_HOME) { !it.shown }.shown)
            assertEquals(JsonPrimitive(true), server.calendars.getValue("home")["isSubscribed"])
        }

    @Test
    fun theDefaultMovesToTheChosenCalendar() =
        runTest {
            server.addCalendar("Work", "work")
            val repository = synced()
            val work = CalendarKey(ALEX_ACCOUNT, "work")

            assertEquals(ChangeResult.Saved, repository.makeDefault(work))

            assertEquals(true, repository.calendar(work) { it.accountDefault }.accountDefault)
            assertEquals(false, repository.calendar(ALEX_HOME) { !it.accountDefault }.accountDefault)
        }

    @Test
    fun aDefaultSaysThatItWaitsUntilTheServerHasIt() =
        runTest {
            server.addCalendar("Work", "work")
            val repository = synced()
            val work = CalendarKey(ALEX_ACCOUNT, "work")
            device.alex.offline = true

            assertEquals(ChangeResult.Waiting, repository.makeDefault(work))
            assertEquals(true, repository.calendar(work) { it.defaultWaits }.accountDefault)
            device.alex.offline = false
            repository.rename(ALEX_HOME, "Family")

            assertEquals(true, repository.calendar(work) { !it.defaultWaits }.accountDefault)
        }

    @Test
    fun aServerThatDoesNotMoveTheDefaultRefused() =
        runTest {
            server.addCalendar("Work", "work")
            val repository = synced()
            device.alex.setError = { _, _ -> "forbidden" }

            val result = repository.makeDefault(CalendarKey(ALEX_ACCOUNT, "work"))

            assertEquals(ChangeResult.Refused, result)
            assertEquals(true, repository.calendar(ALEX_HOME) { it.accountDefault }.accountDefault)
        }

    @Test
    fun aNewCalendarShowsAtOnceAndTakesNoEventsUntilTheServerHasIt() =
        runTest {
            val repository = synced()
            device.alex.offline = true

            assertEquals(ChangeResult.Waiting, repository.create(ALEX_ACCOUNT, "Work", "red"))

            val pending = repository.accounts { it.single().calendars.size == 2 }.single().calendars[1]
            assertEquals("Work", pending.name)
            assertEquals("red", pending.color)
            assertEquals(true, pending.shown)
            assertEquals(CalendarAccess(), pending.access)
        }

    @Test
    fun aRenameOfACalendarThatWaitsToBeCreatedFollowsIt() =
        runTest {
            val repository = synced()
            device.alex.offline = true
            repository.create(ALEX_ACCOUNT, "Work", "red")
            val pending = repository.accounts { it.single().calendars.size == 2 }.single().calendars[1]
            repository.rename(pending.key, "Office")
            device.alex.offline = false
            device.alex.losesAnswer = { false }

            repository.rename(ALEX_HOME, "Family")

            val names = server.calendars.values.map { it["name"] }
            assertEquals(listOf(JsonPrimitive("Family"), JsonPrimitive("Office")), names)
        }

    @Test
    fun aCalendarTheServerNamesKeepsItsFormerKey() =
        runTest {
            val repository = synced()
            device.alex.offline = true
            repository.create(ALEX_ACCOUNT, "Work", "red")
            val pending = repository.accounts { it.single().calendars.size == 2 }.single().calendars[1]
            assertTrue(pending.pending)
            assertFalse(pending.access.editEvents)

            device.alex.offline = false
            repository.rename(ALEX_HOME, "Family")

            val named = repository.accounts { it.single().calendars[1].key != pending.key }.single().calendars[1]
            assertFalse(named.pending)
            assertEquals(pending.key, named.formerKey)
        }

    @Test
    fun aCreateWhoseAnswerWasLostIsNotMadeTwice() =
        runTest {
            val repository = synced()
            device.alex.losesAnswer = { "Calendar/set" in it }
            assertEquals(ChangeResult.Waiting, repository.create(ALEX_ACCOUNT, "Work", "red"))

            device.alex.losesAnswer = { false }
            repository.rename(ALEX_HOME, "Family")

            assertEquals(2, server.calendars.size)
            assertEquals(
                2,
                repository
                    .accounts { it.single().calendars.size == 2 }
                    .single()
                    .calendars.size,
            )
        }

    @Test
    fun aRightTheServerDoesNotNameIsNotGiven() =
        runTest {
            server.addCalendar("Holidays", "holidays", "myRights" to rights(mayRead = false))
            val repository = synced()

            val holidays = repository.calendar(CalendarKey(ALEX_ACCOUNT, "holidays"))

            assertEquals(CalendarAccess(), holidays.access)
            assertEquals(ALEX.id, holidays.key.account.loginId)
        }
}
