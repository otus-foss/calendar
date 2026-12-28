package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.bareAddress
import kotlinx.serialization.json.JsonObject

/**
 * Reads one account: its calendars whole, and its events by what changed since the saved state, or
 * in full when there is none or the server cannot say.
 */
internal class AccountReading(
    private val account: AccountKey,
    private val calls: CalendarAccountCalls,
    private val session: LoginGuard.LoginSession,
    private val cache: CalendarCache,
    private val copy: DeviceCopy,
    private val clock: DeviceClock,
) {
    private val changes = EventChangeReading(account, calls, session, cache, copy)
    private val firstReading = FirstReading(account, calls, changes, session, cache, copy, clock)

    /** With [full], the events are read in full, whatever state is saved. */
    suspend fun read(full: Boolean) {
        val (since, answer) = answerSince(if (full) null else savedPoint())
        val reread = keep(answer)
        val isRead =
            when {
                full -> false
                since == null || reread -> copy.read().serverIds(account).isEmpty() && firstReading.read(begun = null)
                since.isBegun -> readOn(since.state, answer)
                else -> changes.apply(eventStateName(account.accountId), since.state, answer) != null
            }
        if (!isRead) readAll()
        answer.mailPage?.let { MailReading(account, calls, session, copy, clock).read(it) }
    }

    /** The state an earlier reading saved. It [isBegun] when that was a first reading that stopped. */
    private class SavedPoint(
        val state: String,
        val isBegun: Boolean,
    )

    private suspend fun savedPoint(): SavedPoint? =
        saved(eventStateName(account.accountId))?.let { SavedPoint(it, isBegun = false) }
            ?: saved(firstReadName(account.accountId))?.let { SavedPoint(it, isBegun = true) }

    /**
     * The server's answer with what changed since [since]. The changed events come with it, so when it
     * is too large, the answer is one without them and the point null: a full read asks in parts.
     */
    private suspend fun answerSince(since: SavedPoint?): Pair<SavedPoint?, AccountAnswer> {
        val mailState = copy.read().mail[account]?.state
        return try {
            since to calls.read(since?.state, mailState, clock.clock.now())
        } catch (error: JmapException.ResponseTooLarge) {
            if (since == null) throw error
            null to calls.read(null, mailState, clock.clock.now())
        }
    }

    /** Goes on with a first reading that stopped after [begun]. False when the server forgot that state. */
    private suspend fun readOn(
        begun: String,
        answer: AccountAnswer,
    ): Boolean {
        val state = changes.apply(firstReadName(account.accountId), begun, answer) ?: return false
        return firstReading.read(state)
    }

    private suspend fun saved(name: String): String? = cache.readValue(account.loginId, name)

    /**
     * Keeps the calendars and addresses. True when the events must be read in full, since the
     * calendars the user may read changed.
     */
    private suspend fun keep(answer: AccountAnswer): Boolean {
        val calendars = answer.calendars()
        val state = copy.read()
        val known = state.accounts[account] ?: return false
        val updated = account to known.named(answer)
        val reread = state.changesAccess(account, calendars)
        session.commit {
            // Other logins are read at the same time, so the map is only changed, never put back.
            val next = copy.update { it.copy(accounts = it.accounts + updated).withCalendars(account, calendars) }
            cache.save(account.loginId) {
                replaceCalendars(account, state, calendars)
                putAccounts(next.accountsOf(account.loginId))
            }
        }
        return reread
    }

    /** This account with who the user is in it, or as it was when the server does not say. */
    private fun StoredAccount.named(answer: AccountAnswer): StoredAccount =
        try {
            val identities = answer.identities()
            copy(
                addresses = identities.map { it.calendarAddress.bareAddress() }.distinct(),
                userName = identities.firstOrNull()?.name.orEmpty(),
            )
        } catch (expected: JmapException.MethodError) {
            this
        }

    private suspend fun readAll() {
        var found = ids()
        var tries = 1
        while (!found.stable && tries < FULL_READ_TRIES) {
            found = ids()
            tries++
        }
        val events = found.ids.chunked(calls.getBatch).flatMap { calls.eventsInParts(it) }
        replace(events, found.state.takeIf { found.stable }, found.stable)
    }

    private suspend fun ids(): EventIds = calls.allIds(calls.firstEventIds())

    /** Shows [events]. Only a [complete] reading takes others out and saves where it was read. */
    private suspend fun replace(
        events: List<CalendarEvent>,
        state: String?,
        complete: Boolean,
    ) = session.commit {
        cache.save(account.loginId) {
            if (complete) clear(CacheKind.Event, account.accountId)
            putEvents(account.accountId, events)
            putEventState(account.accountId, state)
        }
        copy.update { it.replacingEvents(account, events, complete) }
    }
}
