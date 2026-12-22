package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.isTemporary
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
) {
    /** With [full], the events are read in full, whatever state is saved. */
    suspend fun read(full: Boolean) {
        val saved = if (full) null else cache.readValue(account.loginId, eventStateName(account.accountId))
        val answer = calls.read(saved)
        val reread = keep(answer)
        if (saved == null || reread || !apply(saved, pageOrNull { answer.changes() })) readAll()
    }

    /**
     * Keeps the calendars and addresses. True when the events must be read in full: in another
     * user's account, a calendar that was shared or unshared brings no change of its events.
     */
    private suspend fun keep(answer: AccountAnswer): Boolean {
        val calendars = answer.calendars()
        val state = copy.read()
        val known = state.accounts[account] ?: return false
        val updated = account to known.named(answer)
        val before = state.calendars.filterKeys { it.account == account }.values
        val reread = !known.own && readable(before) != readable(calendars)
        session.commit {
            // Other logins are read at the same time, so the map is only changed, never put back.
            val next = copy.update { it.copy(accounts = it.accounts + updated).withCalendars(account, calendars) }
            cache.save(account.loginId) {
                replaceCalendars(account.accountId, calendars)
                putAccounts(next.accountsOf(account.loginId))
                if (reread) putValue(eventStateName(account.accountId), null)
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

    private fun readable(calendars: Collection<JsonObject>): Set<String> =
        calendars.filter { it.mayRead() }.mapNotNullTo(HashSet()) { it.text("id") }

    /** Applies [page], the changes since [state], and those after it. False when the server cannot say. */
    private suspend fun apply(
        state: String,
        page: EventChangesPage?,
    ): Boolean {
        if (page == null) return false
        keep(page)
        return when {
            !page.hasMore -> true

            // A server that does not move on would be asked forever.
            page.newState == state -> false

            else -> apply(page.newState, pageOrNull { calls.changes(page.newState) })
        }
    }

    private inline fun pageOrNull(read: () -> EventChangesPage?): EventChangesPage? =
        try {
            read()
        } catch (error: JmapException.MethodError) {
            // Stalwart answers a state it does not know with `invalidArguments`, so any lasting error
            // means reading in full; `serverPartialFail` asks for that itself.
            if (error.isTemporary && error.type != "serverPartialFail") throw error
            null
        }

    private suspend fun keep(page: EventChangesPage) =
        session.commit {
            cache.save(account.loginId) {
                remove(CacheKind.Event, account.accountId, page.gone)
                putEvents(account.accountId, page.changed)
                putValue(eventStateName(account.accountId), page.newState)
            }
            copy.update { it.withEvents(account, page.changed, page.gone) }
        }

    private suspend fun readAll() {
        var found = ids()
        var tries = 1
        while (!found.stable && tries < FULL_READ_TRIES) {
            found = ids()
            tries++
        }
        val events = found.ids.chunked(calls.getBatch).flatMap { calls.events(it) }
        replace(events, found.state.takeIf { found.stable }, found.stable)
    }

    /** Every event id, page by page until a page is empty. */
    private suspend fun ids(): EventIds {
        val first = calls.eventIds(position = 0, withState = true)
        val ids = LinkedHashSet(first.ids)
        var page = first
        var position = 0L
        while (page.ids.isNotEmpty()) {
            position += page.ids.size
            page = calls.eventIds(position, withState = false)
            // Events that changed between pages may have moved past the position asked for.
            val moved = page.queryState != first.queryState
            // A page with nothing new means the server does not page, so ids may be missing.
            val stuck = !ids.addAll(page.ids) && page.ids.isNotEmpty()
            if (moved || stuck) return EventIds(ids.toList(), first.state, stable = false)
        }
        return EventIds(ids.toList(), first.state, stable = true)
    }

    /** Shows [events]. Only a [complete] reading takes others out and saves where it was read. */
    private suspend fun replace(
        events: List<CalendarEvent>,
        state: String?,
        complete: Boolean,
    ) = session.commit {
        cache.save(account.loginId) {
            if (complete) clear(CacheKind.Event, account.accountId)
            putEvents(account.accountId, events)
            putValue(eventStateName(account.accountId), state)
        }
        copy.update { it.replacingEvents(account, events, complete) }
    }

    private class EventIds(
        val ids: List<String>,
        val state: String?,
        val stable: Boolean,
    )
}

/** How often a full read starts over when events change while it pages. */
private const val FULL_READ_TRIES = 3
