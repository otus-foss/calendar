package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.unreadAccounts
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlin.time.Instant

/** The device's notifications and alarms, with what reminders keep on it. */
internal class FakePhone : ReminderNotifications {
    val store = InMemoryStringMapStore()
    private val showing = mutableMapOf<OccurrenceKey, String>()
    var alarms = emptyList<Instant>()

    override var allowed = true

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

    /** The user clears the shade. */
    fun clearShade() = showing.clear()
}

/** What reminders follow of [calendars], which show their events through [events]. */
internal fun reminderSources(
    calendars: DeviceCalendars,
    events: EventRepository,
) = ReminderSources(
    events,
    calendars.sync,
    calendars::isAllRead,
    calendars::unreadAccounts,
    calendars::sendWaiting,
)
