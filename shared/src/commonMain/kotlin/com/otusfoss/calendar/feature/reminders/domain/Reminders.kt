package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.core.jmap.login.LoginLifecycle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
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
    /** The accounts whose events are still on their way, as during a first sync. */
    val unreadAccounts: suspend () -> Set<AccountKey>,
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
) : LoginLifecycle {
    private val running = Mutex()
    private var last: LastCheck? = null

    /** The days [follow] watches. Each check moves them on, as a change of the zone can set the date back. */
    private val days = MutableStateFlow(reminderDays(device.clock.clock.now(), device.clock.zone()))

    suspend fun check() {
        withContext(context) {
            running.withLock {
                if (!sources.allRead()) return@withLock
                // Asked before the events, so an account read in between still counts as unread.
                val unread = sources.unreadAccounts()
                val reminders = sources.events.reminders(device.clock)
                val now = device.clock.clock.now()
                val due = if (device.notifications.allowed) reminders.filter { it.at <= now } else emptyList()
                val waiting = if (device.notifications.allowed) post(due, now) else emptySet()
                // Noted also while notifications are off, so one that comes due then still sounds later.
                shown.add(
                    due.filterNot { it.subject in waiting },
                    planned = reminders.filter { it.at >= now },
                    now = now,
                )
                device.alarms.set(wakeTimes(reminders, now))
                days.value = reminderDays(now, device.clock.zone())
                last = LastCheck(now, unread)
            }
        }
    }

    /** Checks now and after every change of events, calendars, or the time zone, until cancelled. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun follow() {
        days
            .flatMapLatest(sources.events::occurrences)
            .collectLatest {
                delay(SETTLE)
                check()
            }
    }

    /**
     * One notification per event, from its latest due reminder. One that the device knew before it
     * came due sounds, and so does one that came due while the first sync still brought its event;
     * one that was past before, as of an event saved just now or right after signing in, is only
     * noted as shown. One on screen is brought up to date without a sound, one the user cleared
     * stays away, and one whose event no longer holds it goes, as when the event moved to later.
     * At most [NOTIFICATION_LIMIT] show, the latest due first. Returns the events that had no room,
     * which are not noted as shown, so they show once there is room.
     */
    private suspend fun post(
        due: List<Reminder>,
        now: Instant,
    ): Set<Pair<Any, LocalDateTime>> {
        val showing = device.notifications.showing()
        val events =
            due.groupBy { it.subject }.values.map { ofEvent ->
                val latest = ofEvent.maxBy { it.at }
                latest.copy(copies = ofEvent.flatMap { it.keys }.distinct() - latest.occurrence.key)
            }
        val wanted =
            events
                .map { it to ((it.at >= now || shown.knew(it) || cameDueUnread(it)) && it !in shown) }
                .filter { (reminder, sounds) -> sounds || reminder.keys.any { it in showing } }
                .sortedByDescending { (reminder, _) -> reminder.at }
        val fitting = wanted.take(NOTIFICATION_LIMIT)
        // Taken down first, so the ones that follow find room.
        (showing - fitting.map { (reminder, _) -> reminder.occurrence.key }.toSet())
            .forEach(device.notifications::remove)
        fitting.forEach { (reminder, sounds) -> device.notifications.show(reminder, silent = !sounds) }
        return wanted.drop(NOTIFICATION_LIMIT).map { (reminder, _) -> reminder.subject }.toSet()
    }

    /** Whether [reminder] came due since the last check, while its account's events were still on their way. */
    private fun cameDueUnread(reminder: Reminder): Boolean =
        last?.let { check -> reminder.at >= check.at && reminder.keys.any { it.event.account in check.unread } } == true

    /**
     * Forgets the login and takes its notifications down. A check that runs meanwhile may still
     * post one of them, so this waits for it and then checks again, without the login's events.
     */
    override suspend fun removed(loginId: String) {
        running.withLock { shown.removed(loginId) }
        check()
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

/** When a check ran, and the accounts whose events were still on their way. */
private class LastCheck(
    val at: Instant,
    val unread: Set<AccountKey>,
)
