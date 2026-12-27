package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Starts the entry of a reminder the device knew before it came due; a shown one starts with a time. */
private const val PLANNED = "+"

/** How long an entry outlives its event, whose end may still be moved. */
private val KEPT_AFTER_END = 7.days

/**
 * Which reminders were shown, or were known before they came due, kept on the device until a week
 * after their events, so none shows twice: not after a restart, and not when the event turns up in
 * another account. Removing a login forgets its part, since the entries name its events.
 */
class ShownReminders(
    private val store: StringMapStore,
) : LoginLifecycle {
    /** Held while the store is read and written back, so a removal and a check cannot mix. */
    private val lock = Mutex()

    operator fun contains(reminder: Reminder): Boolean {
        val entries = store.read()
        return reminder.marks().any { it.key in entries }
    }

    /** Whether the device knew [reminder] before it came due. */
    fun knew(reminder: Reminder): Boolean {
        val entries = store.read()
        return reminder.marks().any { PLANNED + it.key in entries }
    }

    /**
     * Notes [shown] as shown and [planned] as known ahead at the check at [now], and forgets those
     * whose events were over a week before it.
     */
    suspend fun add(
        shown: List<Reminder>,
        planned: List<Reminder>,
        now: Instant,
    ) = lock.withLock {
        val stored = store.read()
        val added = entries(shown) + entries(planned).mapKeys { PLANNED + it.key }
        val oldest = (now - KEPT_AFTER_END).toEpochMilliseconds()
        val next = stored.filterValues { it.substringBefore(' ').toLong() > oldest } + added
        if (next != stored) store.write(next)
    }

    override suspend fun removed(loginId: String) =
        lock.withLock {
            // An entry is its event's end and the logins it names, and goes with the last of them.
            store.write(
                store
                    .read()
                    .mapValues { (_, value) -> value.split(' ').filter { it != loginId } }
                    .filterValues { it.size > 1 }
                    .mapValues { it.value.joinToString(" ") },
            )
        }

    private fun entries(reminders: List<Reminder>): Map<String, String> =
        reminders
            .flatMap { reminder ->
                val ends = reminder.ends.toEpochMilliseconds()
                reminder.marks().map { (mark, logins) -> mark to "$ends ${logins.joinToString(" ")}" }
            }.toMap()

    /**
     * What a reminder is known by, each with the logins whose events it names. Its events' keys hold
     * when the title changes, and its `uid` holds when the event turns up under another key. When
     * the device's zone changes, the instant holds for an event with a zone and the clock time for
     * one without, such as a whole-day one.
     */
    private fun Reminder.marks(): Map<String, Set<String>> {
        val times = listOf(at.toString(), "${occurrence.time.start} $before")
        val byKey = keys.map { it.tag to setOf(it.event.account.loginId) }
        val byUid = occurrence.uid?.let { uid -> uid to keys.mapTo(HashSet()) { it.event.account.loginId } }
        return (byKey + listOfNotNull(byUid))
            .flatMap { (name, logins) -> times.map { "$it $name" to logins } }
            .toMap()
    }
}
