package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.time.DeviceClock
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
    private val clock: DeviceClock,
) {
    /** With [full], the events are read in full, whatever state is saved. */
    suspend fun read(full: Boolean) {
        var saved = if (full) null else cache.readValue(account.loginId, eventStateName(account.accountId))
        val mailState = copy.read().mail[account]?.state
        val answer =
            try {
                calls.read(saved, mailState, clock.clock.now())
            } catch (error: JmapException.ResponseTooLarge) {
                if (saved == null) throw error
                // The changed events come with this answer. A full read asks for them in parts.
                saved = null
                calls.read(null, mailState, clock.clock.now())
            }
        val reread = keep(answer)
        if (saved == null || reread || !apply(saved, pageOrNull { answer.changes() })) readAll()
        answer.mailPage?.let { MailReading(account, calls, session, copy, clock).read(it) }
    }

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

    /**
     * Applies [page], the changes since [state], and those after it. False when the server cannot say.
     * Once a page did not reach the disk, the saved state stays before it, so a restart reads it again.
     */
    private suspend fun apply(
        state: String,
        page: EventChangesPage?,
        pages: Int = 1,
        saved: Boolean = true,
    ): Boolean {
        if (page == null) return false
        val kept = keep(page, saveState = saved)
        return when {
            !page.hasMore -> true

            // A server that does not move on, or never ends, would be asked forever.
            page.newState == state || pages == MAX_PAGES -> false

            else -> apply(page.newState, pageOrNull { calls.changes(page.newState) }, pages + 1, kept)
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
        } catch (expected: JmapException.ResponseTooLarge) {
            null
        }

    /** True when the page and its state are on the disk. */
    private suspend fun keep(
        page: EventChangesPage,
        saveState: Boolean,
    ): Boolean =
        session.commit {
            val written =
                cache.save(account.loginId) {
                    remove(CacheKind.Event, account.accountId, page.gone)
                    putEvents(account.accountId, page.changed)
                    if (saveState) putValue(eventStateName(account.accountId), page.newState)
                }
            copy.update { it.withEvents(account, page.changed, page.gone) }
            saveState && written
        }

    private suspend fun readAll() {
        var found = ids()
        var tries = 1
        while (!found.stable && tries < FULL_READ_TRIES) {
            found = ids()
            tries++
        }
        val events = found.ids.chunked(calls.getBatch).flatMap { events(it) }
        replace(events, found.state.takeIf { found.stable }, found.stable)
    }

    /** The events [ids], asked for in halves while one answer would be too large. */
    private suspend fun events(ids: List<String>): List<CalendarEvent> =
        try {
            calls.events(ids)
        } catch (error: JmapException.ResponseTooLarge) {
            if (ids.size == 1) throw error
            ids.chunked((ids.size + 1) / 2).flatMap { events(it) }
        }

    /** Every event id, page by page until a page is empty. */
    private suspend fun ids(): EventIds {
        val first = calls.eventIds(position = 0, withState = true)
        val ids = LinkedHashSet(first.ids)
        var page = first
        var position = 0L
        var pages = 1
        while (page.ids.isNotEmpty()) {
            if (++pages > MAX_PAGES || ids.size > MAX_EVENT_IDS) {
                throw JmapException.MethodError("serverFail", "The list of events does not end")
            }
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

/** The most pages of changes or ids, and the most ids, so that a server cannot keep a sync running. */
private const val MAX_PAGES = 1_000
private const val MAX_EVENT_IDS = 100_000
