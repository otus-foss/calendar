package com.otusfoss.calendar.feature.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.service.notification.StatusBarNotification
import com.otusfoss.calendar.AndroidReminderAlarms
import com.otusfoss.calendar.AndroidReminderNotifications
import com.otusfoss.calendar.OtusCalendarApplication
import com.otusfoss.calendar.app.CalendarDeviceStores
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.fakeCalendarServer
import com.otusfoss.calendar.feature.reminders.domain.ReminderDevice
import com.otusfoss.calendar.feature.reminders.domain.ReminderSources
import com.otusfoss.calendar.sample.FakeCalendarSync
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.robolectric.Shadows.shadowOf
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** A clock the test moves, in the zone the device is in. */
class TestClock : Clock {
    var zone = TimeZone.of("Europe/Zurich")
    private var now = SampleCalendars.now.toInstant(zone)
    val device = DeviceClock(this) { zone }

    override fun now(): Instant = now

    /** Stands the clock at [time] on [day] of October 2026. */
    fun moveTo(
        day: Int,
        time: String,
    ) = moveTo(LocalDate(2026, 10, day).atTime(LocalTime.parse(time)))

    fun moveTo(time: LocalDateTime) {
        now = time.toInstant(zone)
    }
}

/** Calendar on a device whose events and clock the test holds, with notifications allowed. */
open class ReminderTestApplication : OtusCalendarApplication() {
    val clock = TestClock()
    private val details = mutableMapOf<OccurrenceKey, EventDetails>()
    val events = FakeEventRepository(emptyList(), details)
    val sync = FakeCalendarSync()

    /** How often background work asked to send the waiting changes, and whether some still wait. */
    var sends = 0
        private set
    var waiting = false
    private val stores = mutableMapOf<String, InMemoryStringMapStore>()

    override fun createServices(): CalendarServices =
        CalendarServices(
            stores = CalendarDeviceStores({ name, _ -> stores.getOrPut(name) { InMemoryStringMapStore() } }),
            io = Dispatchers.Unconfined,
            reminderDevice =
                ReminderDevice(
                    AndroidReminderNotifications(this, clock.device) {
                        DateFormatter(DateFormatPreference.DayMonthYearDots, "de-CH")
                    },
                    AndroidReminderAlarms(this),
                    clock.device,
                ),
            sources =
                ReminderSources(events, sync, allRead = { true }, unreadAccounts = { emptySet() }) {
                    sends++
                    waiting
                },
        ) { JmapClient(fakeCalendarServer()) }

    override fun onCreate() {
        shadowOf(this).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        super.onCreate()
    }

    /** The events the device has from now on. */
    fun have(vararg occurrences: Occurrence) {
        events.events.value = occurrences.toList()
    }

    /** Gives [occurrence] its reminders; without this an event reminds 15 minutes before. */
    fun remind(
        occurrence: Occurrence,
        before: List<Duration>,
    ) {
        details[occurrence.key] = EventDetails(occurrence, reminders = before)
    }

    fun check() = runBlocking { checkNotNull(services.reminders).check() }

    private val manager get() = getSystemService(NotificationManager::class.java)

    fun posted(): List<StatusBarNotification> = manager.activeNotifications.sortedBy { it.title }

    fun titles(): List<String> = posted().map { it.title }

    /** The user swipes every notification away. */
    fun clearNotifications() = manager.cancelAll()

    /** The alarms the device holds. On this Android version only reminders set any. */
    fun reminderAlarms() =
        shadowOf(getSystemService(AlarmManager::class.java)).scheduledAlarms.sortedBy { it.triggerAtMs }

    /** When the alarms go off, on the device's clock. */
    fun alarms(): List<LocalDateTime> =
        reminderAlarms().map { Instant.fromEpochMilliseconds(it.triggerAtMs).toLocalDateTime(clock.zone) }
}

internal val StatusBarNotification.title: String
    get() = notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

internal val StatusBarNotification.text: String
    get() = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

/** Whether the latest post of it made no sound. */
internal val StatusBarNotification.quiet: Boolean
    get() = notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0

internal fun october(
    day: Int,
    time: String,
): LocalDateTime = LocalDate(2026, 10, day).atTime(LocalTime.parse(time))
