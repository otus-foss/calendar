package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.patch
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChangeQueueTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")

    /** A started app that has synced [server] once. */
    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private fun DeviceCalendars.title(key: EventKey) =
        events.events.value
            ?.get(key)
            ?.json
            ?.title()

    @Test
    fun aChangeShowsAtOnceAndReachesTheServer() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()

            val result = calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }

            assertEquals(ChangeResult.Saved, result)
            assertEquals("Dinner", calendars.title(alexEvent(lunch)))
            assertEquals(listOf("Dinner"), server.titles())
        }

    @Test
    fun aChangeMadeOfflineSurvivesARestartAndGoesOutLater() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.offline = true

            assertEquals(ChangeResult.Waiting, calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) })
            assertEquals("Dinner", calendars.title(alexEvent(lunch)))

            val restarted = start(device)
            assertTrue(restarted.sendWaiting(), "still waits for the network")
            assertEquals("Dinner", restarted.title(alexEvent(lunch)))

            device.alex.offline = false
            assertEquals(false, restarted.sendWaiting())
            assertEquals(listOf("Dinner"), server.titles())
        }

    @Test
    fun aNewEventKeepsItsKeyOnceTheServerNamesItAlsoAfterARestart() =
        runTest {
            val calendars = synced()
            lateinit var key: EventKey

            calendars.events.save { key = create(ALEX_HOME, event("Lunch")) }
            calendars.sync.refresh()

            assertEquals("Lunch", calendars.title(key))
            assertEquals(1, checkNotNull(calendars.events.events.value).size)
            val restarted = start(device)
            restarted.sync.refresh()
            assertEquals("Lunch", restarted.title(key))
        }

    @Test
    fun aKeyOutlivesALostCacheOnceTheServerNamedTheEvent() =
        runTest {
            val calendars = synced()
            lateinit var key: EventKey
            calendars.events.save { key = create(ALEX_HOME, event("Lunch")) }
            device.cache.forget(ALEX.id)

            val restarted = start(device)
            restarted.sync.refresh()

            assertEquals("Lunch", restarted.title(key))
        }

    @Test
    fun changesToAnEventThatWaitsToBeCreatedFollowItInOrder() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            lateinit var key: EventKey
            calendars.events.save { key = create(ALEX_HOME, event("Lunch")) }
            calendars.events.save { patch(key, titled("Dinner")) }
            calendars.events.save { patch(key, patch("description" to null, "title" to "Supper")) }

            assertEquals("Supper", calendars.title(key))
            device.alex.offline = false
            calendars.sync.refresh()

            assertEquals(listOf("Supper"), server.titles())
            assertEquals("Supper", calendars.title(key))
            assertEquals(3, device.alex.calls("CalendarEvent/set"))
        }

    @Test
    fun aRefusedChangeIsTakenBack() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.setError = { _, _ -> "forbidden" }

            val result = calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }

            assertEquals(ChangeResult.Refused, result)
            assertEquals("Lunch", calendars.title(alexEvent(lunch)))
        }

    @Test
    fun aRefusedCreateTakesTheChangesMadeOnTopOfIt() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            lateinit var key: EventKey
            calendars.events.save { key = create(ALEX_HOME, event("Lunch")) }
            calendars.events.save { patch(key, titled("Dinner")) }
            device.alex.offline = false
            device.alex.setError = { _, id -> "overQuota".takeIf { id == "new" } }

            calendars.sync.refresh()

            assertNull(calendars.title(key))
            assertEquals(1, device.alex.calls("CalendarEvent/set"))
            assertEquals(false, calendars.sendWaiting())
        }

    @Test
    fun aRateLimitKeepsTheChangeForLater() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.setError = { _, _ -> "rateLimit" }

            assertEquals(ChangeResult.Waiting, calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) })

            device.alex.setError = { _, _ -> null }
            assertEquals(false, calendars.sendWaiting())
            assertEquals(listOf("Dinner"), server.titles())
        }

    @Test
    fun aDeleteOfAnEventThatIsGoneCountsAsSaved() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            server.removeEvent(lunch)

            assertEquals(ChangeResult.Saved, calendars.events.save { delete(alexEvent(lunch)) })
            assertNull(calendars.title(alexEvent(lunch)))
        }

    @Test
    fun aChangeOfAnEventThatIsGoneIsRefusedAndTheEventLeaves() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            server.removeEvent(lunch)

            val result = calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }

            assertEquals(ChangeResult.Refused, result)
            assertNull(calendars.title(alexEvent(lunch)))
        }

    @Test
    fun aChangeTheServerKeepsFailingOnIsDroppedWhileItTakesOthers() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.methodError = { method, arguments ->
                "serverFail".takeIf { method == "CalendarEvent/set" && "update" in arguments }
            }

            assertEquals(ChangeResult.Waiting, calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) })
            assertTrue(calendars.sendWaiting())
            assertEquals(false, calendars.sendWaiting(), "the third failure drops it")

            assertEquals("Lunch", calendars.title(alexEvent(lunch)))
        }

    @Test
    fun whatStaysAfterUndoFitsTheEventWithoutTheUndoneChange() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            val yes = JsonPrimitive(true)
            val guest = JsonObject(mapOf("p1" to JsonObject(mapOf("name" to JsonPrimitive("Nina")))))

            val held =
                calendars.events.hold {
                    val made = mapOf("keywords" to JsonObject(mapOf("a" to yes)), "participants" to guest)
                    patch(alexEvent(lunch), JsonObject(made))
                }
            calendars.events.save {
                val onTop =
                    mapOf(
                        "keywords/a" to JsonNull,
                        "keywords/b" to yes,
                        "keywords/c" to yes,
                        "participants/p1/name" to JsonPrimitive("Nina Rossi"),
                    )
                patch(alexEvent(lunch), JsonObject(onTop))
            }
            held.undo()

            val stored = server.events.getValue(lunch)
            assertEquals(JsonObject(mapOf("b" to yes, "c" to yes)), stored["keywords"])
            assertNull(stored["participants"], "nobody is there to rename")
        }

    @Test
    fun aLaterChangeOfADateOutlivesTheFirstOneTakenBack() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            val date = "2026-03-09T10:00:00"

            fun change(vararg values: Pair<String, String?>) = JsonObject(mapOf(date to patch(*values)))

            val held =
                calendars.events.hold {
                    val first = mapOf("recurrenceOverrides" to change("start" to "2026-03-09T12:00:00"))
                    patch(alexEvent(lunch), JsonObject(first))
                }
            calendars.events.save { patch(alexEvent(lunch), patch("recurrenceOverrides/$date/title" to "Brunch")) }
            held.undo()

            assertEquals(change("title" to "Brunch"), server.events.getValue(lunch)["recurrenceOverrides"])
        }

    @Test
    fun whatLeftTheQueueStartsItsCountAgain() {
        val tries = QueueTries(maxTries = 2)
        tries.reachedLimit("a")

        tries.keep(setOf("b"))

        assertEquals(false, tries.reachedLimit("a"))
    }

    @Test
    fun undoSendsWhatWaitedBehindTheHeldChange() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            val held = calendars.events.hold { delete(alexEvent(lunch)) }
            calendars.events.save { patch(alexEvent(lunch), titled("Dinner")) }

            held.undo()

            assertEquals(listOf("Dinner"), server.titles())
        }
}
