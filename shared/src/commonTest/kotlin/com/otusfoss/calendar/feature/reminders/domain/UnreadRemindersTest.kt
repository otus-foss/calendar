package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.alert
import com.otusfoss.calendar.core.events.data.alerts
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.LockableCache
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

/** While the device cannot read what it keeps, an event it does not list is not taken for gone. */
class UnreadRemindersTest {
    private val cache = LockableCache()
    private val device = TestDevice(cache = cache)
    private val phone = FakePhone()

    // "Lunch" is on 2 March 2026 at 10:00 and reminds then, which is now.
    private suspend fun TestScope.remindedOfLunch() {
        device.alex.accounts
            .getValue("a")
            .putEvent(JsonObject(event("Lunch") + alerts(alert("PT0S"))))
        val calendars = start(device)
        calendars.sync.refresh()
        reminders(calendars).check()
        assertEquals(listOf("Lunch"), phone.titles())
        assertEquals(2, phone.alarms.size)
    }

    private fun reminders(calendars: DeviceCalendars): Reminders {
        val clock = DeviceClock(FixedClock(Instant.parse("2026-03-02T10:00:00Z"))) { TimeZone.UTC }
        val events = StoredEventRepository(calendars, clock, EmptyCoroutineContext)
        val sources = ReminderSources(events, calendars.sync, calendars::isAllRead, calendars::sendWaiting)
        val notifications = phone
        val alarms = ReminderAlarms { phone.alarms = it }
        val shown = ShownReminders(phone.store)
        return Reminders(sources, ReminderDevice(notifications, alarms, clock), shown, EmptyCoroutineContext)
    }

    @Test
    fun aLockedDatabaseTakesNothingBack() =
        runTest {
            remindedOfLunch()

            cache.locked = true
            reminders(start(device)).check()

            assertEquals(listOf("Lunch"), phone.titles())
            assertEquals(2, phone.alarms.size)
        }

    @Test
    fun anUnreadableLoginStoreTakesNothingBack() =
        runTest {
            remindedOfLunch()

            device.loginsLocked = true
            reminders(start(device)).check()

            assertEquals(listOf("Lunch"), phone.titles())
            assertEquals(2, phone.alarms.size)
        }

    @Test
    fun theCheckRunsAgainOnceASyncReadTheLoginsOffline() =
        runTest {
            remindedOfLunch()
            device.alex.offline = true
            device.loginsLocked = true
            val restarted = start(device)
            restarted.copy.read()
            device.loginsLocked = false

            restarted.sync.refresh()
            phone.alarms = emptyList()
            reminders(restarted).check()

            assertEquals(listOf("Lunch"), phone.titles())
            assertEquals(2, phone.alarms.size)
        }

    private class FakePhone : ReminderNotifications {
        val store = InMemoryStringMapStore()
        private val showing = mutableMapOf<OccurrenceKey, String>()
        var alarms = emptyList<Instant>()

        override val allowed = true

        override fun showing(): Set<OccurrenceKey> = showing.keys.toSet()

        override fun show(
            reminder: Reminder,
            silent: Boolean,
        ) {
            showing[reminder.occurrence.key] = reminder.occurrence.title
        }

        override fun remove(key: OccurrenceKey) {
            showing.remove(key)
        }

        fun titles(): List<String> = showing.values.toList()
    }

    private class FixedClock(
        private val time: Instant,
    ) : Clock {
        override fun now(): Instant = time
    }
}
