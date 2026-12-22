package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** What reminders and background work follow. */
class ReminderSources(
    /** Every login's events. */
    val events: EventRepository,
    /** Brings the changes made elsewhere. */
    val sync: CalendarSync,
    /** False while the device could not read all it keeps, so a missing event may only be unread. */
    val allRead: suspend () -> Boolean,
    /** Sends the changes that wait for the server; true while some still do. */
    val sendWaiting: suspend () -> Boolean,
)

/** How long [Reminders.follow] waits for more changes before it runs, as a sync brings many. */
private val SETTLE = 500.milliseconds

/**
 * Keeps the device's notifications and alarms right for the events it has. [check] is safe to run
 * whenever anything may have changed: it shows what is due, takes back what no longer holds, and
 * sets the next alarms. It does nothing while the device could not read all it keeps, since an
 * event it does not list may only be unread. Runs never overlap.
 */
class Reminders(
    private val sources: ReminderSources,
    private val device: ReminderDevice,
    private val shown: ShownReminders,
    private val context: CoroutineContext,
) {
    private val running = Mutex()

    suspend fun check() {
        withContext(context) {
            running.withLock {
                if (!sources.allRead()) return@withLock
                val reminders = sources.events.reminders(device.clock)
                val now = device.clock.clock.now()
                if (device.notifications.allowed) post(reminders.filter { it.at <= now }, now)
                device.alarms.set(wakeTimes(reminders, now))
            }
        }
    }

    /** Checks now and after every change of events, calendars, or the time zone, until cancelled. */
    suspend fun follow() {
        sources.events
            .occurrences(reminderDays(device.clock.today()))
            .collectLatest {
                delay(SETTLE)
                check()
            }
    }

    /**
     * One notification per event, from its latest due reminder. One that came due since the last
     * check sounds; one that was past before, as of an event saved just now or right after signing
     * in, is only noted as shown. One on screen is
     * brought up to date without a sound, one the user cleared stays away, and one whose event no
     * longer holds it goes, as when the event moved to later.
     */
    private suspend fun post(
        due: List<Reminder>,
        now: Instant,
    ) {
        val showing = device.notifications.showing()
        val since = shown.lastCheck ?: now
        val events =
            due.groupBy { it.content }.values.map { ofEvent ->
                val latest = ofEvent.maxBy { it.at }
                latest.copy(copies = ofEvent.flatMap { it.keys }.distinct() - latest.occurrence.key)
            }
        events.forEach { reminder ->
            val sounds = reminder.at >= since && reminder !in shown
            if (sounds || reminder.keys.any { it in showing }) device.notifications.show(reminder, silent = !sounds)
        }
        (showing - events.map { it.occurrence.key }.toSet()).forEach(device.notifications::remove)
        shown.add(due, now)
    }

    /**
     * When to run again: as each reminder comes due, or its event ends, at most [ALARM_LIMIT] times,
     * and once [PLANNED_AHEAD] has passed. The last of these runs plans the ones after it.
     */
    private fun wakeTimes(
        reminders: List<Reminder>,
        now: Instant,
    ): List<Instant> =
        reminders
            .map { if (it.at > now) it.at else it.ends }
            .filter { it < now + PLANNED_AHEAD }
            .distinct()
            .sorted()
            .take(ALARM_LIMIT - 1) + (now + PLANNED_AHEAD)
}
