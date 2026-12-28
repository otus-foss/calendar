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
    ): String? = apply(name, state, pageOrNull { answer.changes() })

    /** Asks for the changes since [state] and applies them in the same way. */
    suspend fun apply(
        name: String,
        state: String,
    ): String? = apply(name, state, pageOrNull { calls.changes(state) })

    private suspend fun apply(
        name: String,
        state: String,
        page: EventChangesPage?,
        pages: Int = 1,
    ): String? {
        if (page == null) return null
        keep(name, page)
        return when {
            !page.hasMore -> page.newState

            // A server that does not move on, or never ends, would be asked forever.
            page.newState == state || pages == MAX_PAGES -> null

            else -> apply(name, page.newState, pageOrNull { calls.changes(page.newState) }, pages + 1)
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
