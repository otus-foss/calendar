package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** The entry for the time of the last check; a mark starts with a time, so none is called this. */
private const val LAST_CHECK = "last-check"

/** How long an entry outlives its event, whose end may still be moved. */
private val KEPT_AFTER_END = 7.days

/**
 * Which reminders were shown, kept on the device until a week after their events, so none shows twice:
 * not after a restart, and not when the event turns up in another account. Removing a login forgets
 * its part, since the entries name its events.
 */
class ShownReminders(
    private val store: StringMapStore,
) : LoginLifecycle {
    /** Held while the store is read and written back, so a removal and a check cannot mix. */
    private val lock = Mutex()

    /** When [add] last ran, which is each check with notifications allowed; null before the first. */
    val lastCheck: Instant?
        get() = store.read()[LAST_CHECK]?.toLongOrNull()?.let(Instant::fromEpochMilliseconds)

    operator fun contains(reminder: Reminder): Boolean {
        val shown = store.read()
        return reminder.marks().any { it in shown }
    }

    /**
     * Notes [reminders] as shown at the check at [now], and forgets those whose events were over a
     * week before it.
     */
    suspend fun add(
        reminders: List<Reminder>,
        now: Instant,
    ) = lock.withLock {
        val stored = store.read()
        val added =
            reminders.flatMap { reminder ->
                val login = reminder.occurrence.key.event.account.loginId
                reminder.marks().map { it to "${reminder.ends.toEpochMilliseconds()} $login" }
            }
        val oldest = (now - KEPT_AFTER_END).toEpochMilliseconds()
        val kept = stored.filterValues { it.substringBefore(' ').toLong() > oldest }
        val next = kept + added + (LAST_CHECK to now.toEpochMilliseconds().toString())
        if (next != stored) store.write(next)
    }

    override suspend fun removed(loginId: String) =
        lock.withLock {
            store.write(store.read().filterValues { it.substringAfter(' ') != loginId })
        }

    /**
     * What a reminder is known by. Its events' keys hold when the title changes, and what it says
     * holds when the event turns up under another key. When the device's zone changes, the instant
     * holds for an event with a zone and the clock time for one without, such as a whole-day one.
     */
    private fun Reminder.marks(): List<String> {
        val times = listOf(at.toString(), "${occurrence.time.start} $before")
        val names =
            keys.map { it.tag } + "${content.title}\n${content.time.start}\n${content.time.end}\n${content.place}"
        return names.flatMap { name -> times.map { "$it $name" } }
    }
}
