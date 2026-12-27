package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.alert
import com.otusfoss.calendar.core.events.data.alerts
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What a check shows as time passes and events change. "Lunch" is on 2 March 2026 at 10:00. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReminderCheckTest {
    private val device = TestDevice()
    private val server = device.alex.accounts.getValue("a")
    private val phone = FakePhone()
    private var now = at("2026-03-02T09:40:00Z")
    private var zone: TimeZone = TimeZone.UTC
    private val clock =
        DeviceClock(
            object : Clock {
                override fun now(): Instant = this@ReminderCheckTest.now
            },
        ) { zone }

    private fun at(text: String) = Instant.parse(text)

    private fun put(
        title: String,
        alert: JsonObject = alert("PT0S"),
        vararg more: Pair<String, JsonElement>,
    ): String = server.putEvent(JsonObject(event(title) + alerts(alert) + more))

    private suspend fun TestScope.synced(): DeviceCalendars = start(device, clock).also { it.sync.refresh() }

    private fun events(calendars: DeviceCalendars) = StoredEventRepository(calendars, clock, EmptyCoroutineContext)

    private fun reminders(
        calendars: DeviceCalendars,
        events: EventRepository = events(calendars),
    ) = Reminders(
        ReminderSources(events, calendars.sync, calendars::isAllRead, calendars::sendWaiting),
        ReminderDevice(phone, { phone.alarms = it }, clock),
        ShownReminders(phone.store),
        EmptyCoroutineContext,
    )

    @Test
    fun oneThatCameDueWhileNotificationsWereOffSoundsOnceAllowed() =
        runTest {
            put("Lunch")
            val reminders = reminders(synced())
            phone.allowed = false
            reminders.check()

            phone.allowed = true
            now = at("2026-03-02T10:01:00Z")
            reminders.check()

            assertEquals(listOf("Lunch"), phone.titles())
        }

    @Test
    fun oneWithoutRoomOnScreenShowsOnceThereIsRoom() =
        runTest {
            repeat(NOTIFICATION_LIMIT) { put("Standup $it") }
            put("Lunch", alert("-PT15M"))
            val reminders = reminders(synced())
            reminders.check()

            now = at("2026-03-02T10:01:00Z")
            reminders.check()
            assertEquals(NOTIFICATION_LIMIT, phone.titles().size)
            assertEquals(false, "Lunch" in phone.titles())

            phone.clearShade()
            reminders.check()
            assertEquals(listOf("Lunch"), phone.titles())
        }

    @Test
    fun onePastBeforeTheDeviceKnewItStaysQuiet() =
        runTest {
            val calendars = synced()
            val reminders = reminders(calendars)
            reminders.check()
            put("Lunch", alert("-PT15M"))
            calendars.sync.refresh()

            now = at("2026-03-02T09:50:00Z")
            reminders.check()

            assertEquals(emptyList(), phone.titles())
        }

    @Test
    fun aMeetingMovedBetweenTheReadsRemindsAtItsNewTime() =
        runTest {
            val lunch = put("Lunch")
            val calendars = synced()
            val stored = events(calendars)
            val moving =
                object : EventRepository by stored {
                    override fun event(key: OccurrenceKey) =
                        flow {
                            val later = "start" to JsonPrimitive("2026-03-02T11:00:00")
                            server.putEvent(JsonObject(event("Lunch") + alerts(alert("PT0S")) + later), lunch)
                            calendars.sync.refresh()
                            emitAll(stored.event(key))
                        }
                }
            now = at("2026-03-02T10:00:00Z")

            reminders(calendars, moving).check()

            assertEquals(emptyList(), phone.titles())
            assertContains(phone.alarms, at("2026-03-02T11:00:00Z"))
        }

    @Test
    fun aShortMeetingThatIsOverNoLongerReminds() =
        runTest {
            put("Lunch", more = arrayOf("duration" to JsonPrimitive("PT5M")))
            val reminders = reminders(synced())
            reminders.check()

            now = at("2026-03-02T10:10:00Z")
            reminders.check()

            assertEquals(emptyList(), phone.titles())
        }

    @Test
    fun aDeadlineBeforeMidnightStaysIntoTheNextDay() =
        runTest {
            put(
                "Deadline",
                more = arrayOf("start" to JsonPrimitive("2026-03-02T23:55:00"), "duration" to JsonPrimitive("PT0S")),
            )
            now = at("2026-03-02T23:54:00Z")
            val reminders = reminders(synced())
            reminders.check()

            now = at("2026-03-03T00:02:00Z")
            reminders.check()

            assertEquals(listOf("Deadline"), phone.titles())
        }

    @Test
    fun hoursPassAndDaysKeepTheirClockTimeAsTheClocksChange() =
        runTest {
            // Zurich turns its clocks forward on 29 March 2026.
            val start = "start" to JsonPrimitive("2026-03-29T10:00:00")
            put("Hours", alert("-PT24H"), start)
            put("Day", alert("-P1D"), start)
            zone = TimeZone.of("Europe/Zurich")
            now = at("2026-03-27T12:00:00Z")

            reminders(synced()).check()

            assertContains(phone.alarms, at("2026-03-28T08:00:00Z"))
            assertContains(phone.alarms, at("2026-03-28T09:00:00Z"))
        }

    @Test
    fun aDismissalOnAnotherDeviceTakesTheReminderDown() =
        runTest {
            val lunch = put("Lunch")
            val calendars = synced()
            val reminders = reminders(calendars)
            now = at("2026-03-02T09:55:00Z")
            reminders.check()
            now = at("2026-03-02T10:00:00Z")
            reminders.check()
            assertEquals(listOf("Lunch"), phone.titles())

            val dismissed = "acknowledged" to JsonPrimitive("2026-03-02T10:01:00Z")
            server.putEvent(JsonObject(event("Lunch") + alerts(JsonObject(alert("PT0S") + dismissed))), lunch)
            calendars.sync.refresh()
            reminders.check()

            assertEquals(emptyList(), phone.titles())
        }

    @Test
    fun aRemovalDuringACheckLeavesNothingOfTheLogin() =
        runTest {
            put("Lunch")
            val calendars = synced()
            val stored = events(calendars)
            val holding = CompletableDeferred<Unit>()
            val goOn = CompletableDeferred<Unit>()
            val slow =
                object : EventRepository by stored {
                    override fun event(key: OccurrenceKey) =
                        stored.event(key).onEach {
                            holding.complete(Unit)
                            goOn.await()
                        }
                }
            val reminders = reminders(calendars, slow)
            now = at("2026-03-02T10:00:00Z")
            val check = launch { reminders.check() }
            // The check has Alex's event in hand from here on.
            holding.await()

            calendars.removing(ALEX.id)
            device.logins.remove(ALEX.id)
            calendars.removed(ALEX.id)
            val removal = launch(start = CoroutineStart.UNDISPATCHED) { reminders.removed(ALEX.id) }
            goOn.complete(Unit)
            check.join()
            removal.join()

            assertEquals(emptyList(), phone.titles())
            assertEquals(emptySet(), phone.store.read().keys)
        }

    @Test
    fun anOpenAppFollowsTheDateAZoneChangeSetsBack() =
        runTest {
            // 00:05 on Thursday in New York, which is Wednesday evening in Los Angeles.
            zone = TimeZone.of("America/New_York")
            now = at("2026-03-05T05:05:00Z")
            val calendars = synced()
            val reminders = reminders(calendars)
            backgroundScope.launch { reminders.follow() }
            advanceTimeBy(1.seconds)
            zone = TimeZone.of("America/Los_Angeles")
            reminders.check()
            advanceTimeBy(10.seconds)

            val wednesday = "start" to JsonPrimitive("2026-03-04T21:30:00")
            calendars.events.save {
                create(ALEX_HOME, JsonObject(event("Call") + alerts(alert("-PT5M")) + wednesday))
            }
            advanceTimeBy(1.seconds)

            assertContains(phone.alarms, at("2026-03-05T05:25:00Z"))
        }
}
