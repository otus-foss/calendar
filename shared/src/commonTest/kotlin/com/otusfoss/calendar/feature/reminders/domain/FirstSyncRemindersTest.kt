package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.alert
import com.otusfoss.calendar.core.events.data.alerts
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Reminders run while the first sync still brings events. */
class FirstSyncRemindersTest {
    private val device = TestDevice().apply { alex.objectLimit = 3 }
    private val sounded = mutableListOf<String>()
    private var time = Instant.parse("2026-03-02T09:50:00Z")

    // As the phone, it keeps what is on screen, and only a reminder that is not silent counts as told.
    private val notifications =
        object : ReminderNotifications {
            private val showing = mutableSetOf<OccurrenceKey>()
            override val allowed = true

            override fun showing(): Set<OccurrenceKey> = showing.toSet()

            override fun show(
                reminder: Reminder,
                silent: Boolean,
            ) {
                showing += reminder.occurrence.key
                if (!silent) sounded += reminder.occurrence.title
            }

            override fun remove(key: OccurrenceKey) {
                showing -= key
            }
        }

    @Test
    fun everyReminderThatComesDueDuringTheFirstSyncSoundsOnce() =
        runTest {
            val server = device.alex.accounts.getValue("a")
            repeat(20) {
                server.putEvent(JsonObject(event("Old $it") + ("start" to JsonPrimitive("2025-03-02T10:00:00"))))
            }
            // On 2 March 2026 at 10:00, where they remind. More than one request brings.
            val due = (1..7).map { "Due $it" }
            due.forEach { server.putEvent(JsonObject(event(it) + alerts(alert("PT0S")))) }
            val clock =
                DeviceClock(
                    object : Clock {
                        override fun now() = time
                    },
                ) { TimeZone.UTC }
            val calendars = start(device, clock)
            val events = StoredEventRepository(calendars, clock, EmptyCoroutineContext)
            val sources = ReminderSources(events, calendars.sync, calendars::isAllRead, calendars::sendWaiting)
            val phone = ReminderDevice(notifications, alarms = {}, clock)
            val reminders = Reminders(sources, phone, ShownReminders(InMemoryStringMapStore()), EmptyCoroutineContext)
            var checksOfAPart = 0
            var seen: Any? = null
            // As [Reminders.follow], it checks after each change of the events.
            device.alex.beforeAnswer = {
                val now = calendars.events.events.value
                if (now !== seen) {
                    reminders.check()
                    if (now.orEmpty().size in 1 until server.events.size) checksOfAPart++
                }
                seen = now
                time += 3.minutes
            }

            calendars.sync.refresh()
            reminders.check()

            assertTrue(checksOfAPart > 1)
            assertEquals(due, sounded.sorted())
        }
}
