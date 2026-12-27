package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.isTemporary

/** Brings the events the device has of one account up to date by what changed since a state. */
internal class EventChangeReading(
    private val account: AccountKey,
    private val calls: CalendarAccountCalls,
    private val session: LoginGuard.LoginSession,
    private val cache: CalendarCache,
    private val copy: DeviceCopy,
) {
    /** Whether the cache has every page so far. After a gap it keeps its old state, so the next sync asks again. */
    private var allSaved = true

    /**
     * Applies the changes since [state], of which [answer] has the first page. Each page is saved
     * together with the state it leads to, under [name]. Gives the last of these states, or null when
     * the server cannot say what changed.
     */
    suspend fun apply(
        name: String,
        state: String,
        answer: AccountAnswer,
    ): String? = apply(name, state, pageOrNull { answer.changes() }?.let { withLost(state, it) })

    /** Asks for the changes since [state] and applies them in the same way. */
    suspend fun apply(
        name: String,
        state: String,
    ): String? = apply(name, state, pageOrNull { calls.changes(state) })

    /**
     * [page] with the events made here that are gone: `/changes` may leave out one made and deleted since [state]
     * (RFC 8620, section 5.2). An event with a waiting change is left to that change.
     */
    private suspend fun withLost(
        state: String,
        page: EventChangesPage,
    ): EventChangesPage {
        if (page.newState == state) return page
        val made = copy.read().names[account].orEmpty()
        val listed = page.changed.mapTo(HashSet()) { it.id }
        val missing =
            made.keys
                .filterNot { it in listed }
                .chunked(calls.getBatch)
                .flatMap { calls.missing(it) }
        // Read after the requests, so a change saved while they ran counts too.
        val waiting = copy.read().waiting.mapTo(HashSet()) { it.target }
        val lost = missing.filterNot { made[it] in waiting }
        return EventChangesPage(page.oldState, page.newState, page.hasMore, page.changed, page.gone + lost)
    }

    private suspend fun apply(
        name: String,
        state: String,
        page: EventChangesPage?,
    ): String? {
        if (page == null) return null
        keep(name, page)
        return when {
            !page.hasMore -> page.newState

            // A server that does not move on would be asked forever.
            page.newState == state -> null

            else -> apply(name, page.newState)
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

    private suspend fun keep(
        name: String,
        page: EventChangesPage,
    ) = session.commit {
        allSaved = allSaved &&
            cache.save(account.loginId) {
                remove(CacheKind.Event, account.accountId, page.gone)
                putEvents(account.accountId, page.changed)
                putValue(name, page.newState)
            }
        copy.update { it.withEvents(account, page.changed, page.gone) }
    }
}
