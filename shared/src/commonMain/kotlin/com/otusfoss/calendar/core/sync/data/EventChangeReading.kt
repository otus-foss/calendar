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
    ): String? = apply(name, state, pageOrNull { answer.changes() }?.let { unlessLost(state, it) })

    /** Asks for the changes since [state] and applies them in the same way. */
    suspend fun apply(
        name: String,
        state: String,
    ): String? = apply(name, state, pageOrNull { calls.changes(state) })

    /**
     * [page], or null when it may miss a deletion, so the account is read in full: `/changes` may leave out an
     * event made and deleted since [state] (RFC 8620, section 5.2). So the events made here are asked for by id,
     * except those a full read had, whose deletion the server must list, and those with a waiting change.
     */
    private suspend fun unlessLost(
        state: String,
        page: EventChangesPage,
    ): EventChangesPage? {
        if (page.newState == state) return page
        val now = copy.read()
        val skip = page.changed.mapNotNullTo(HashSet(page.gone)) { it.id }
        cache.readValue(account.loginId, madeReadName(account.accountId))?.let { skip += it.split(' ') }
        val here = now.serverIds(account)
        val waiting = now.waiting.mapTo(HashSet()) { it.target }
        val asked = now.names[account].orEmpty().filter { (id, own) -> id in here && id !in skip && own !in waiting }
        val lost = asked.keys.chunked(calls.getBatch).any { calls.missing(it).isNotEmpty() }
        return page.takeUnless { lost }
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
