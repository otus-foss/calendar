package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.time.DeviceClock
import kotlin.time.Instant

/** The most alarms set at once. Android allows an app 500. */
const val ALARM_LIMIT: Int = 64

/**
 * The most reminders on screen at once. Android drops what an app posts past its own limit, 25 on
 * Android 11, without a word.
 */
const val NOTIFICATION_LIMIT: Int = 20

/** The device's notifications, as reminders use them. */
interface ReminderNotifications {
    /** Whether the device lets reminders show. */
    val allowed: Boolean

    /** The events whose reminder is on screen, with the copies each one stands for. */
    fun showing(): Set<OccurrenceKey>

    /** Shows [reminder], in place of one on screen for its event. A [silent] one makes no sound. */
    fun show(
        reminder: Reminder,
        silent: Boolean,
    )

    fun remove(key: OccurrenceKey)
}

/** The device's alarms. */
fun interface ReminderAlarms {
    /** Runs the reminders again at each of [times], at most [ALARM_LIMIT], in place of the times set before. */
    fun set(times: List<Instant>)
}

/** The device's side of reminders, which a platform that has them passes in. */
class ReminderDevice(
    val notifications: ReminderNotifications,
    val alarms: ReminderAlarms,
    val clock: DeviceClock = DeviceClock(),
)
