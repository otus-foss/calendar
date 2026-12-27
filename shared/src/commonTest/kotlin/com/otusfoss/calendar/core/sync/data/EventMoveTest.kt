package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.NINA_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EventMoveTest {
    private val device = TestDevice(ALEX, NINA)
    private val server = device.alex.accounts.getValue("a")

    @Test
    fun withinAnAccountTheEventKeepsItsKey() =
        runTest {
            val work = server.addCalendar("Work")
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            lateinit var moved: EventKey

            calendars.events.save { moved = move(alexEvent(lunch), CalendarKey(ALEX_HOME.account, work)) }

            assertEquals(alexEvent(lunch), moved)
            assertEquals(
                setOf(work),
                server.events
                    .getValue(lunch)
                    .getValue("calendarIds")
                    .jsonObject.keys,
            )
        }

    @Test
    fun intoAnotherAccountItIsCreatedThereAndThenDeletedHere() =
        runTest {
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            val team = CalendarKey(AccountKey(ALEX.id, "b"), shared.addCalendar("Team"))
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            lateinit var moved: EventKey

            val result = calendars.events.save { moved = move(alexEvent(lunch), team, titled("Team lunch")) }

            assertEquals(ChangeResult.Saved, result)
            assertEquals(emptyList(), server.titles())
            assertEquals(listOf("Team lunch"), shared.titles())
            assertEquals(
                "uid-Lunch",
                calendars.events.events.value
                    ?.get(moved)
                    ?.uid,
            )
            assertNull(
                calendars.events.events.value
                    ?.get(alexEvent(lunch)),
            )
        }

    @Test
    fun acrossLoginsTheDeleteWaitsForTheCreate() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            device.nina.offline = true

            assertEquals(ChangeResult.Waiting, calendars.events.save { move(alexEvent(lunch), NINA_HOME) })
            calendars.sync.refresh()
            assertEquals(listOf("Lunch"), server.titles())

            device.nina.offline = false
            calendars.sync.refresh()

            assertEquals(emptyList(), server.titles())
            assertEquals(
                listOf("Lunch"),
                device.nina.accounts
                    .getValue("a")
                    .titles(),
            )
        }

    @Test
    fun removingTheLoginItWasMovedToKeepsTheEventWhereItWas() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            device.nina.offline = true
            calendars.events.save { move(alexEvent(lunch), NINA_HOME) }

            calendars.removing(NINA.id)
            device.logins.remove(NINA.id)
            calendars.removed(NINA.id)
            calendars.sync.refresh()

            assertEquals(listOf("Lunch"), server.titles())
            assertEquals(
                "uid-Lunch",
                calendars.events.events.value
                    ?.get(alexEvent(lunch))
                    ?.uid,
            )
            assertEquals(false, calendars.sendWaiting())
        }

    @Test
    fun movingAnEventThatIsGoneIsRefused() =
        runTest {
            val calendars = start(device)
            calendars.sync.refresh()

            val result = calendars.events.save { move(alexEvent("gone"), NINA_HOME) }

            assertEquals(ChangeResult.Refused, result)
            assertEquals(
                emptyList(),
                device.nina.accounts
                    .getValue("a")
                    .titles(),
            )
        }

    @Test
    fun aRefusedCreateKeepsTheEventWhereItWas() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            device.nina.setError = { _, _ -> "forbidden" }
            lateinit var moved: EventKey

            val result = calendars.events.save { moved = move(alexEvent(lunch), NINA_HOME) }

            assertEquals(ChangeResult.Refused, result)
            assertEquals(listOf("Lunch"), server.titles())
            assertNull(
                calendars.events.events.value
                    ?.get(moved),
            )
            assertEquals(
                "uid-Lunch",
                calendars.events.events.value
                    ?.get(alexEvent(lunch))
                    ?.uid,
            )
        }

    @Test
    fun aMoveTakesAlongWhatAnotherDeviceChangedSinceTheLastSync() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            val room = "description" to JsonPrimitive("Room 942")
            server.putEvent(JsonObject(event("Lunch") + room), lunch)

            calendars.events.save { move(alexEvent(lunch), NINA_HOME, titled("Team lunch")) }

            val moved =
                device.nina.accounts
                    .getValue("a")
                    .events.values
                    .single()
            assertEquals("Team lunch" to room.second, moved.title() to moved["description"])
            assertEquals(emptyList(), server.titles())
        }

    @Test
    fun aChangeAfterTheCopyWasMadeKeepsTheOriginalAndTakesTheCopyBack() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            val room = "description" to JsonPrimitive("Room 942")
            device.alex.losesAnswer = { "CalendarEvent/set" in it }
            assertEquals(ChangeResult.Waiting, calendars.events.save { move(alexEvent(lunch), NINA_HOME) })
            device.alex.losesAnswer = { false }
            // The delete got no answer and never arrived, and another device wrote to the original since.
            server.putEvent(JsonObject(event("Lunch") + room), lunch)

            calendars.sync.refresh()
            calendars.sync.refresh()

            assertEquals(room.second, server.events.getValue(lunch)["description"])
            assertEquals(emptyList(), ninasTitles())
        }

    @Test
    fun aMoveThatStillWaitsIsRefusedOnceTheEventIsDeletedElsewhere() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            device.nina.offline = true
            calendars.events.save { move(alexEvent(lunch), NINA_HOME) }
            server.removeEvent(lunch)

            device.nina.offline = false
            calendars.sync.refresh()

            assertEquals(emptyList(), ninasTitles())
        }

    /** Moves an event to Nina, where the answer to the delete of the original is lost. */
    private suspend fun DeviceCalendars.moveWithoutAnswer(event: String) {
        device.alex.losesAnswer = { "CalendarEvent/set" in it }
        assertEquals(ChangeResult.Waiting, events.save { move(alexEvent(event), NINA_HOME) })
        device.alex.losesAnswer = { false }
    }

    private fun ninasTitles() =
        device.nina.accounts
            .getValue("a")
            .titles()

    @Test
    fun aMoveWhoseLastAnswerWasLostStaysOnceTheOldAccountTakesNoMoreChanges() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            calendars.moveWithoutAnswer(lunch)
            server.readOnly = true

            calendars.sync.refresh()
            assertEquals(false, calendars.sendWaiting())

            assertEquals(emptyList(), server.titles())
            assertEquals(listOf("Lunch"), ninasTitles())
        }

    @Test
    fun aMoveWhoseLastAnswerWasLostStaysOnceTheOldAccountIsGone() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            calendars.moveWithoutAnswer(lunch)
            device.alex.accounts.remove("a")

            calendars.sync.refresh()
            assertEquals(false, calendars.sendWaiting())

            assertEquals(listOf("Lunch"), ninasTitles())
        }

    @Test
    fun aDeleteTheServerNeverGotGoesOutAgain() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            calendars.moveWithoutAnswer(lunch)
            server.putEvent(event("Lunch"), lunch)

            calendars.sync.refresh()

            assertEquals(emptyList(), server.titles())
            assertEquals(listOf("Lunch"), ninasTitles())
        }
}
