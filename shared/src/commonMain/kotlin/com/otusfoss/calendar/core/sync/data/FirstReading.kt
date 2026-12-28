package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Reads the events of an account the device has none of yet. The weeks around today come first, and
 * what came is saved at once, so a reading that stops goes on from there.
 *
 * Until the end the events are saved with the state from before the first of them was read
 * ([firstReadName]), not as the account's event state. Every event here is at least as new as that
 * state, so the changes since then put right what was read. An event that is not here has not come
 * yet, and is never taken for deleted.
 */
internal class FirstReading(
    private val account: AccountKey,
    private val calls: CalendarAccountCalls,
    private val changes: EventChangeReading,
    private val session: LoginGuard.LoginSession,
    private val cache: CalendarCache,
    private val copy: DeviceCopy,
    private val clock: DeviceClock,
) {
    /** Whether the cache has every event the copy has. Not known of what an earlier reading saved. */
    private var allSaved = false

    /** What the cache has and the copy does not yet. */
    private val unshown = mutableListOf<CalendarEvent>()

    /**
     * Reads what is missing. [begun] is the state of an earlier reading that stopped, whose events
     * are up to date with it. False when the server cannot answer this way, so the events must be
     * read in full at once.
     */
    suspend fun read(
        begun: String?,
        tries: Int = FULL_READ_TRIES,
    ): Boolean {
        val before = copy.read().serverIds(account)
        val first = calls.firstEventIds(near())
        val since = begun ?: first.state
        val listed = fetch(first, before, begins = since.takeIf { begun == null })
        return when {
            listed == null -> {
                false
            }

            // Only the ids as they were at that very state say what is gone. The changes may leave out
            // an event that was made and deleted since.
            listed.stable && listed.state == since -> {
                finish(since, gone = before - listed.ids)
                true
            }

            else -> {
                catchUp(since, tries - 1)
            }
        }
    }

    /** Applies what changed [since] and reads again. Without [tries] left, the next sync does that. */
    private suspend fun catchUp(
        since: String,
        tries: Int,
    ): Boolean {
        val now = changes.apply(firstReadName(account.accountId), since)
        allSaved = false
        return now != null && (tries == 0 || read(now, tries))
    }

    /**
     * Fetches what the device does not [have], the near events first, and gives every id. Null when
     * the server did not say what is near.
     */
    private suspend fun fetch(
        first: EventIdPage,
        have: Set<String>,
        begins: String?,
    ): EventIds? {
        val near = first.near ?: return null
        val soon = near - have
        val wanted = soon + (first.ids - have)
        val batches = wanted.chunked(calls.getBatch)
        // The near events are saved and shown together: a check of the reminders before all of them are
        // here would take those of the missing ones for past. Others fill up the last batch, so a small
        // calendar comes with one request.
        val together = maxOf(1, soon.chunked(calls.getBatch).size)
        val opening = batches.take(together).flatMap { calls.eventsInParts(it) }
        if (opening.isNotEmpty()) save(opening, begins)
        show()
        val listed = calls.allIds(first)
        val later = batches.drop(together).flatten() + (listed.ids - have - wanted)
        try {
            later.chunked(calls.getBatch).forEach {
                save(calls.eventsInParts(it))
                // Whoever follows the events goes through all of them each time. Doubling what they have
                // keeps that work in proportion to the calendar.
                if (unshown.size >= copy.read().events.size) show()
            }
        } finally {
            // Also after a lost connection, or the next sync would fetch these again.
            withContext(NonCancellable) { show() }
        }
        return listed
    }

    private suspend fun show() {
        if (unshown.isEmpty()) return
        session.commit {
            copy.update { it.withEvents(account, unshown, emptyList()) }
            unshown.clear()
        }
    }

    /** Saves [events]. With [begins], they are the first ones, of a reading from that state. */
    private suspend fun save(
        events: List<CalendarEvent>,
        begins: String? = null,
    ) = session.commit {
        val saved =
            cache.save(account.loginId) {
                if (begins != null) {
                    // Rows that no longer open would stay among them.
                    clear(CacheKind.Event, account.accountId)
                    putEventState(account.accountId, null)
                    putValue(firstReadName(account.accountId), begins)
                }
                putEvents(account.accountId, events)
            }
        allSaved = saved && (begins != null || allSaved)
        unshown += events
    }

    /** Takes out what is [gone] and saves [state] as the account's event state, with every event it is for. */
    private suspend fun finish(
        state: String,
        gone: Set<String>,
    ) = session.commit {
        val events = copy.read().eventsOf(account).filterNot { it.id in gone }
        cache.save(account.loginId) {
            if (allSaved) {
                remove(CacheKind.Event, account.accountId, gone)
            } else {
                clear(CacheKind.Event, account.accountId)
                putEvents(account.accountId, events)
            }
            putEventState(account.accountId, state)
        }
        copy.update { it.withEvents(account, emptyList(), gone) }
    }

    private fun near(): LocalDateRange {
        val today = clock.today()
        return today.minus(NEAR_BEFORE, DateTimeUnit.DAY)..today.plus(NEAR_AFTER, DateTimeUnit.DAY)
    }
}

/** The Schedule opens on the week before this one and later days. */
private const val NEAR_BEFORE = 14

/** Reminders look 35 days ahead, and the server counts days in another zone. */
private const val NEAR_AFTER = 37
