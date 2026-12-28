package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.rights
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val SHARED = AccountKey(ALEX.id, "b")

/** What shows once the user's rights to the calendars of a shared account change. */
class CalendarAccessTest {
    private val device = TestDevice()
    private val shared = device.alex.account("b", "nina@cal.test", own = false)
    private val team = shared.addCalendar("Team")
    private val studio = shared.addCalendar("Studio")

    private fun allow(
        calendar: String,
        mayRead: Boolean,
    ) {
        shared.calendars[calendar] =
            JsonObject(shared.calendars.getValue(calendar) + ("myRights" to rights(mayRead)))
    }

    private fun DeviceCalendars.titles(): Set<String> =
        events.events.value
            .orEmpty()
            .values
            .map { it.json.title() }
            .toSet()

    /** A change of the other calendar, whose answer brings every calendar of the account. */
    private suspend fun TestScope.hideStudio(calendars: DeviceCalendars) {
        val repository = StoredCalendarRepository(calendars, backgroundScope)
        assertEquals(ChangeResult.Saved, repository.setShown(CalendarKey(SHARED, studio), false))
    }

    private suspend fun TestScope.synced(): DeviceCalendars {
        shared.putEvent(event("Planning", team))
        shared.putEvent(event("Retro", studio))
        return start(device).also { it.sync.refresh() }
    }

    private fun fullReads() = device.alex.calls("CalendarEvent/query")

    @Test
    fun aLoginWithOnlyASharedAccountHidesWhatMayNoLongerBeRead() =
        runTest {
            device.alex.accounts.remove("a")
            val calendars = synced()
            allow(team, mayRead = false)
            allow(studio, mayRead = false)

            calendars.sync.refresh()

            assertEquals(emptySet(), calendars.titles())
        }

    @Test
    fun accessTakenAwayHidesItsEventsWithTheAnswerToAChange() =
        runTest {
            val calendars = synced()
            allow(team, mayRead = false)

            hideStudio(calendars)

            assertEquals(setOf("Retro"), calendars.titles())
            val restarted = start(device).also { it.isAllRead() }
            assertEquals(setOf("Retro"), restarted.titles())
            val before = fullReads()
            restarted.sync.refresh()
            assertTrue(fullReads() > before, "reads the account in full")
            assertEquals(setOf("Retro"), restarted.titles())
        }

    @Test
    fun accessGivenWithTheAnswerToAChangeReadsTheAccountInFull() =
        runTest {
            allow(team, mayRead = false)
            val calendars = start(device).also { it.sync.refresh() }
            // As a real server has it: the event was there all along, and sharing changes none.
            val review = event("Review", team)
            shared.events["shared"] = JsonObject(review + ("id" to JsonPrimitive("shared")))
            allow(team, mayRead = true)

            hideStudio(calendars)
            calendars.sync.refresh()

            assertEquals(setOf("Review"), calendars.titles())
        }

    @Test
    fun accessTakenAwayHidesItsEventsAlsoWhileTheFullReadFails() =
        runTest {
            val calendars = synced()
            allow(team, mayRead = false)
            device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "CalendarEvent/query" } }

            calendars.sync.refresh()

            assertEquals(setOf("Retro"), calendars.titles())
        }

    @Test
    fun aCalendarNoLongerSharedHidesItsEventsAtOnce() =
        runTest {
            val calendars = synced()
            shared.calendars.remove(team)
            device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "CalendarEvent/query" } }

            calendars.sync.refresh()

            assertEquals(setOf("Retro"), calendars.titles())
        }

    @Test
    fun aNewCalendarThatCannotBeReadBackLeavesTheOthersAsTheyWere() =
        runTest {
            val calendars = synced()
            device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "Calendar/get" } }

            StoredCalendarRepository(calendars, backgroundScope).create(SHARED, "Ideas", "red")

            val names =
                calendars.copy.state.value.calendars
                    .filterKeys { it.account == SHARED }
                    .values
                    .map { it.text("name") }
            assertEquals(setOf("Team", "Studio", "Ideas"), names.toSet())
            assertEquals(setOf("Planning", "Retro"), calendars.titles())
        }
}
