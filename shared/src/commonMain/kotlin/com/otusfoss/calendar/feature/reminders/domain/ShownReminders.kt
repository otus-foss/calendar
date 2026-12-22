package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.storage.StringMapStore
import kotlin.time.Instant

/**
 * Which reminders were shown, kept on the device until their events are over, so none shows twice:
 * not after a restart, and not when the event turns up in another account. Removing a login forgets
 * its part, since the entries name its events.
 */
class ShownReminders(
    private val store: StringMapStore,
) : LoginLifecycle {
    operator fun contains(reminder: Reminder): Boolean {
        val shown = store.read()
        return reminder.marks().any { it in shown }
    }

    /** Notes [reminders] as shown, and forgets those whose events are over at [now]. */
    fun add(
        reminders: List<Reminder>,
        now: Instant,
    ) {
        val stored = store.read()
        val added =
            reminders.flatMap { reminder ->
                val login = reminder.occurrence.key.event.account.loginId
                reminder.marks().map { it to "${reminder.ends.toEpochMilliseconds()} $login" }
            }
        val kept = stored.filterValues { it.substringBefore(' ').toLong() > now.toEpochMilliseconds() }
        val next = kept + added
        if (next != stored) store.write(next)
    }

    override suspend fun removed(loginId: String) {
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
